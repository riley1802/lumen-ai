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

/** Base for all AST nodes. */
sealed class Node { abstract val line: Int }

sealed class Expr : Node()
sealed class Stmt : Node()

// --- expressions -------------------------------------------------------------

data class IntLit(val value: Int, override val line: Int) : Expr()
data class StrLit(val value: String, override val line: Int) : Expr()
data class BoolLit(val value: Boolean, override val line: Int) : Expr()
data class NoneLit(override val line: Int) : Expr()
data class Ident(val name: String, override val line: Int) : Expr()

data class ListLit(val items: List<Expr>, override val line: Int) : Expr()

data class Unary(val op: String, val operand: Expr, override val line: Int) : Expr()
data class Binary(val op: String, val left: Expr, val right: Expr, override val line: Int) : Expr()

data class Call(val callee: Expr, val args: List<Expr>, override val line: Int) : Expr()

data class Index(val target: Expr, val index: Expr, override val line: Int) : Expr()

// --- statements --------------------------------------------------------------

data class ExprStmt(val expr: Expr, override val line: Int) : Stmt()
data class Assign(val name: String, val value: Expr, override val line: Int) : Stmt()
data class IndexAssign(val target: Expr, val index: Expr, val value: Expr, override val line: Int) : Stmt()

data class IfStmt(
  val cond: Expr,
  val then: List<Stmt>,
  val elifs: List<Pair<Expr, List<Stmt>>>,
  val elseBlock: List<Stmt>,
  override val line: Int,
) : Stmt()

data class WhileStmt(val cond: Expr, val body: List<Stmt>, override val line: Int) : Stmt()
data class ForStmt(val varName: String, val iter: Expr, val body: List<Stmt>, override val line: Int) : Stmt()

data class FuncDef(
  val name: String,
  val params: List<String>,
  val body: List<Stmt>,
  override val line: Int,
) : Stmt()

data class ReturnStmt(val value: Expr?, override val line: Int) : Stmt()
data class BreakStmt(override val line: Int) : Stmt()
data class ContinueStmt(override val line: Int) : Stmt()
data class PassStmt(override val line: Int) : Stmt()

/** A whole script = list of top-level statements. */
data class Program(val body: List<Stmt>)
