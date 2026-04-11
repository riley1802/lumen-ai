/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab.dsl

import com.google.ai.edge.gallery.customtasks.gardenlab.world.Action
import com.google.ai.edge.gallery.customtasks.gardenlab.world.Sim
import com.google.ai.edge.gallery.customtasks.gardenlab.world.World

/**
 * Runtime value in the DSL.
 *
 * The set of representable values is deliberately tiny: int, bool, string, list, function,
 * and none. No floats, no dicts, no classes. Everything else is an error.
 */
sealed class Value {
  object None : Value()
  data class Int(val v: kotlin.Int) : Value()
  data class Bool(val v: Boolean) : Value()
  data class Str(val v: String) : Value()
  data class Lst(val items: MutableList<Value>) : Value()
  data class Func(val def: FuncDef, val env: Environment) : Value()
  /** Builtin, implemented in Kotlin. */
  data class Builtin(val name: String, val fn: (List<Value>, Interpreter) -> Value) : Value()
}

fun Value.truthy(): Boolean = when (this) {
  Value.None -> false
  is Value.Bool -> v
  is Value.Int -> v != 0
  is Value.Str -> v.isNotEmpty()
  is Value.Lst -> items.isNotEmpty()
  is Value.Func, is Value.Builtin -> true
}

fun Value.display(): String = when (this) {
  Value.None -> "None"
  is Value.Bool -> if (v) "True" else "False"
  is Value.Int -> v.toString()
  is Value.Str -> v
  is Value.Lst -> items.joinToString(", ", "[", "]") { it.display() }
  is Value.Func -> "<function ${def.name}>"
  is Value.Builtin -> "<builtin $name>"
}

/** Lexical scope. */
class Environment(val parent: Environment? = null) {
  private val vars = mutableMapOf<String, Value>()

  fun define(name: String, v: Value) { vars[name] = v }

  fun get(name: String): Value? = vars[name] ?: parent?.get(name)

  fun set(name: String, v: Value): Boolean {
    if (vars.containsKey(name)) { vars[name] = v; return true }
    if (parent?.set(name, v) == true) return true
    return false
  }

  /** Used for assignments — Python-style: always writes to current scope. */
  fun assign(name: String, v: Value) {
    vars[name] = v
  }
}

/** Thrown by `return`. Caught by function call sites. */
private class ReturnSignal(val value: Value) : RuntimeException() {
  override fun fillInStackTrace() = this
}

/** Thrown by `break`. Caught by loop sites. */
private object BreakSignal : RuntimeException() {
  private fun readResolve(): Any = BreakSignal
  override fun fillInStackTrace() = this
}

/** Thrown by `continue`. Caught by loop sites. */
private object ContinueSignal : RuntimeException() {
  private fun readResolve(): Any = ContinueSignal
  override fun fillInStackTrace() = this
}

/**
 * Tree-walking interpreter.
 *
 * One interpreter is created per [run] invocation. It runs a DSL [Program] against a mutable sim
 * world reference, produces an action log, and returns a [RunResult]. The interpreter is the only
 * place that talks to [Sim] — the DSL itself has no access to anything except the builtins we
 * expose in [Builtins].
 */
class Interpreter(
  private val budget: ExecutionBudget,
) {
  private val counter = ExecutionBudget.Counter(budget)
  var world: World = World.initial()
    private set

  /** Per-run log of actions actually applied to the sim. */
  val actionLog: MutableList<String> = mutableListOf()

  /** Lines emitted by print()-ish builtins, for debugging/reporting. */
  val logLines: MutableList<String> = mutableListOf()

  /**
   * Runs [program] against [startWorld]. The same script + same world always produces the same
   * [RunResult]. Stops when the script returns, crashes, or a budget is exceeded.
   */
  fun run(program: Program, startWorld: World): RunResult {
    world = startWorld
    val env = Environment()
    Builtins.install(env)

    var error: String? = null
    try {
      // Two-pass: first install top-level defs so main() can reference siblings.
      for (stmt in program.body) if (stmt is FuncDef) execStmt(stmt, env)
      // Then run top-level non-def statements.
      for (stmt in program.body) if (stmt !is FuncDef) execStmt(stmt, env)
      // If the user defined a main() function, also run it automatically.
      val main = env.get("main")
      if (main is Value.Func && main.def.params.isEmpty()) {
        callFunction(main, emptyList(), line = -1)
      }
    } catch (e: BudgetExceeded) {
      // Clean end of run.
    } catch (e: ScriptRuntimeError) {
      error = e.message
    } catch (e: ReturnSignal) {
      // Top-level return — fine.
    } catch (e: Throwable) {
      error = "internal: ${e.message}"
    }
    return RunResult(
      finalWorld = world,
      actionLog = actionLog.toList(),
      logLines = logLines.toList(),
      error = error,
      ticks = counter.ticks(),
      visits = counter.visits(),
    )
  }

  // --- statements ------------------------------------------------------------

  private fun execBlock(stmts: List<Stmt>, env: Environment) {
    for (s in stmts) execStmt(s, env)
  }

  fun execStmt(stmt: Stmt, env: Environment) {
    counter.bumpNode()
    when (stmt) {
      is ExprStmt -> eval(stmt.expr, env)
      is Assign -> env.assign(stmt.name, eval(stmt.value, env))
      is IndexAssign -> {
        val target = eval(stmt.target, env)
        val idx = eval(stmt.index, env)
        val v = eval(stmt.value, env)
        if (target !is Value.Lst) throw ScriptRuntimeError("index assign on non-list", stmt.line)
        if (idx !is Value.Int) throw ScriptRuntimeError("index must be int", stmt.line)
        val i = idx.v
        if (i !in 0 until target.items.size) throw ScriptRuntimeError("list index out of range", stmt.line)
        target.items[i] = v
      }
      is IfStmt -> {
        val c = eval(stmt.cond, env)
        if (c.truthy()) {
          execBlock(stmt.then, Environment(env))
          return
        }
        for ((cond, body) in stmt.elifs) {
          if (eval(cond, env).truthy()) {
            execBlock(body, Environment(env))
            return
          }
        }
        if (stmt.elseBlock.isNotEmpty()) execBlock(stmt.elseBlock, Environment(env))
      }
      is WhileStmt -> {
        while (eval(stmt.cond, env).truthy()) {
          counter.bumpNode()
          try {
            execBlock(stmt.body, Environment(env))
          } catch (e: RuntimeException) {
            if (e === BreakSignal) break
            if (e === ContinueSignal) continue
            throw e
          }
        }
      }
      is ForStmt -> {
        val iter = eval(stmt.iter, env)
        val items: List<Value> = when (iter) {
          is Value.Lst -> iter.items.toList()
          else -> throw ScriptRuntimeError("for: cannot iterate over ${iter::class.simpleName}", stmt.line)
        }
        for (item in items) {
          counter.bumpNode()
          val loopEnv = Environment(env)
          loopEnv.assign(stmt.varName, item)
          try {
            execBlock(stmt.body, loopEnv)
          } catch (e: RuntimeException) {
            if (e === BreakSignal) break
            if (e === ContinueSignal) continue
            throw e
          }
        }
      }
      is FuncDef -> env.assign(stmt.name, Value.Func(stmt, env))
      is ReturnStmt -> throw ReturnSignal(stmt.value?.let { eval(it, env) } ?: Value.None)
      is BreakStmt -> throw BreakSignal
      is ContinueStmt -> throw ContinueSignal
      is PassStmt -> { /* no-op */ }
    }
  }

  // --- expressions -----------------------------------------------------------

  fun eval(expr: Expr, env: Environment): Value {
    counter.bumpNode()
    return when (expr) {
      is IntLit -> Value.Int(expr.value)
      is StrLit -> Value.Str(expr.value)
      is BoolLit -> Value.Bool(expr.value)
      is NoneLit -> Value.None
      is Ident -> env.get(expr.name)
        ?: throw ScriptRuntimeError("name '${expr.name}' is not defined", expr.line)
      is ListLit -> Value.Lst(expr.items.map { eval(it, env) }.toMutableList())
      is Unary -> {
        val v = eval(expr.operand, env)
        when (expr.op) {
          "not" -> Value.Bool(!v.truthy())
          "-" -> when (v) {
            is Value.Int -> Value.Int(-v.v)
            else -> throw ScriptRuntimeError("bad operand for '-'", expr.line)
          }
          else -> throw ScriptRuntimeError("unknown unary op '${expr.op}'", expr.line)
        }
      }
      is Binary -> evalBinary(expr, env)
      is Call -> {
        val fn = eval(expr.callee, env)
        val args = expr.args.map { eval(it, env) }
        callAny(fn, args, expr.line)
      }
      is Index -> {
        val target = eval(expr.target, env)
        val idx = eval(expr.index, env)
        when (target) {
          is Value.Lst -> {
            if (idx !is Value.Int) throw ScriptRuntimeError("list index must be int", expr.line)
            val i = idx.v
            if (i !in 0 until target.items.size) throw ScriptRuntimeError("list index out of range", expr.line)
            target.items[i]
          }
          is Value.Str -> {
            if (idx !is Value.Int) throw ScriptRuntimeError("string index must be int", expr.line)
            val i = idx.v
            if (i !in 0 until target.v.length) throw ScriptRuntimeError("string index out of range", expr.line)
            Value.Str(target.v[i].toString())
          }
          else -> throw ScriptRuntimeError("cannot index ${target::class.simpleName}", expr.line)
        }
      }
    }
  }

  private fun evalBinary(e: Binary, env: Environment): Value {
    // Short-circuit for logical ops.
    if (e.op == "and") {
      val l = eval(e.left, env)
      if (!l.truthy()) return l
      return eval(e.right, env)
    }
    if (e.op == "or") {
      val l = eval(e.left, env)
      if (l.truthy()) return l
      return eval(e.right, env)
    }
    val l = eval(e.left, env)
    val r = eval(e.right, env)
    return when (e.op) {
      "+" -> when {
        l is Value.Int && r is Value.Int -> Value.Int(l.v + r.v)
        l is Value.Str && r is Value.Str -> Value.Str(l.v + r.v)
        l is Value.Lst && r is Value.Lst -> Value.Lst((l.items + r.items).toMutableList())
        else -> throw ScriptRuntimeError("bad operands for '+'", e.line)
      }
      "-" -> intBinop(l, r, e.line) { a, b -> a - b }
      "*" -> when {
        l is Value.Int && r is Value.Int -> Value.Int(l.v * r.v)
        else -> throw ScriptRuntimeError("bad operands for '*'", e.line)
      }
      "/" -> intBinop(l, r, e.line) { a, b ->
        if (b == 0) throw ScriptRuntimeError("divide by zero", e.line)
        a / b
      }
      "%" -> intBinop(l, r, e.line) { a, b ->
        if (b == 0) throw ScriptRuntimeError("modulo by zero", e.line)
        a % b
      }
      "==" -> Value.Bool(valueEquals(l, r))
      "!=" -> Value.Bool(!valueEquals(l, r))
      "<" -> cmp(l, r, e.line) { a, b -> a < b }
      ">" -> cmp(l, r, e.line) { a, b -> a > b }
      "<=" -> cmp(l, r, e.line) { a, b -> a <= b }
      ">=" -> cmp(l, r, e.line) { a, b -> a >= b }
      else -> throw ScriptRuntimeError("unknown binary op '${e.op}'", e.line)
    }
  }

  private inline fun intBinop(l: Value, r: Value, line: kotlin.Int, f: (kotlin.Int, kotlin.Int) -> kotlin.Int): Value {
    if (l is Value.Int && r is Value.Int) return Value.Int(f(l.v, r.v))
    throw ScriptRuntimeError("expected int operands", line)
  }

  private inline fun cmp(l: Value, r: Value, line: kotlin.Int, f: (kotlin.Int, kotlin.Int) -> Boolean): Value {
    if (l is Value.Int && r is Value.Int) return Value.Bool(f(l.v, r.v))
    throw ScriptRuntimeError("comparisons require int operands", line)
  }

  private fun valueEquals(a: Value, b: Value): Boolean = when {
    a is Value.Int && b is Value.Int -> a.v == b.v
    a is Value.Bool && b is Value.Bool -> a.v == b.v
    a is Value.Str && b is Value.Str -> a.v == b.v
    a is Value.None && b is Value.None -> true
    else -> false
  }

  // --- calls -----------------------------------------------------------------

  private fun callAny(fn: Value, args: List<Value>, line: kotlin.Int): Value {
    return when (fn) {
      is Value.Builtin -> fn.fn(args, this)
      is Value.Func -> callFunction(fn, args, line)
      else -> throw ScriptRuntimeError("not callable: ${fn::class.simpleName}", line)
    }
  }

  private fun callFunction(fn: Value.Func, args: List<Value>, line: kotlin.Int): Value {
    if (args.size != fn.def.params.size) {
      throw ScriptRuntimeError(
        "${fn.def.name}() expected ${fn.def.params.size} args, got ${args.size}",
        line,
      )
    }
    val local = Environment(fn.env)
    fn.def.params.forEachIndexed { i, p -> local.assign(p, args[i]) }
    try {
      execBlock(fn.def.body, local)
    } catch (r: ReturnSignal) {
      return r.value
    }
    return Value.None
  }

  // --- sim bridge (used by Builtins) -----------------------------------------

  /** Apply an action to [world], advancing one tick. */
  fun doAction(action: Action, label: String) {
    counter.bumpTick()
    world = Sim.step(world, action)
    actionLog += label
  }
}

/** Outcome of running a DSL [Program] against a world. */
data class RunResult(
  val finalWorld: World,
  val actionLog: List<String>,
  val logLines: List<String>,
  val error: String?,
  val ticks: Int,
  val visits: Int,
)
