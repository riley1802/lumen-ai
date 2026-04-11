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

/**
 * Recursive-descent parser for GardenScript.
 *
 * Consumes [Token]s emitted by [Lexer]. Throws [ParseError] on the first syntax issue (we don't
 * do error recovery — the agent just rewrites the whole script on the next iteration).
 */
class Parser(private val tokens: List<Token>) {
  private var pos = 0

  fun parseProgram(): Program {
    skipNewlines()
    val stmts = mutableListOf<Stmt>()
    while (!check(TokenType.EOF)) {
      stmts += parseStmt()
      skipNewlines()
    }
    return Program(stmts)
  }

  // --- statements ------------------------------------------------------------

  private fun parseStmt(): Stmt {
    return when (peek().type) {
      TokenType.DEF -> parseDef()
      TokenType.IF -> parseIf()
      TokenType.WHILE -> parseWhile()
      TokenType.FOR -> parseFor()
      TokenType.RETURN -> parseReturn()
      TokenType.BREAK -> { val t = advance(); expectNewline(); BreakStmt(t.line) }
      TokenType.CONTINUE -> { val t = advance(); expectNewline(); ContinueStmt(t.line) }
      TokenType.PASS -> { val t = advance(); expectNewline(); PassStmt(t.line) }
      else -> parseSimpleStmt()
    }
  }

  private fun parseSimpleStmt(): Stmt {
    val line = peek().line
    val expr = parseExpr()
    // Assignment: IDENT '=' expr  OR  index_assign
    if (match(TokenType.ASSIGN)) {
      val value = parseExpr()
      expectNewline()
      return when (expr) {
        is Ident -> Assign(expr.name, value, line)
        is Index -> IndexAssign(expr.target, expr.index, value, line)
        else -> throw ParseError("invalid assignment target", line)
      }
    }
    expectNewline()
    return ExprStmt(expr, line)
  }

  private fun parseDef(): FuncDef {
    val t = expect(TokenType.DEF)
    val name = expect(TokenType.IDENT).lexeme
    expect(TokenType.LPAREN)
    val params = mutableListOf<String>()
    if (!check(TokenType.RPAREN)) {
      params += expect(TokenType.IDENT).lexeme
      while (match(TokenType.COMMA)) {
        params += expect(TokenType.IDENT).lexeme
      }
    }
    expect(TokenType.RPAREN)
    expect(TokenType.COLON)
    val body = parseBlock()
    return FuncDef(name, params, body, t.line)
  }

  private fun parseIf(): IfStmt {
    val t = expect(TokenType.IF)
    val cond = parseExpr()
    expect(TokenType.COLON)
    val thenBody = parseBlock()
    val elifs = mutableListOf<Pair<Expr, List<Stmt>>>()
    var elseBody: List<Stmt> = emptyList()
    while (check(TokenType.ELIF)) {
      advance()
      val ec = parseExpr()
      expect(TokenType.COLON)
      val eb = parseBlock()
      elifs += ec to eb
    }
    if (match(TokenType.ELSE)) {
      expect(TokenType.COLON)
      elseBody = parseBlock()
    }
    return IfStmt(cond, thenBody, elifs, elseBody, t.line)
  }

  private fun parseWhile(): WhileStmt {
    val t = expect(TokenType.WHILE)
    val cond = parseExpr()
    expect(TokenType.COLON)
    val body = parseBlock()
    return WhileStmt(cond, body, t.line)
  }

  private fun parseFor(): ForStmt {
    val t = expect(TokenType.FOR)
    val v = expect(TokenType.IDENT).lexeme
    expect(TokenType.IN)
    val iter = parseExpr()
    expect(TokenType.COLON)
    val body = parseBlock()
    return ForStmt(v, iter, body, t.line)
  }

  private fun parseReturn(): ReturnStmt {
    val t = expect(TokenType.RETURN)
    val value = if (check(TokenType.NEWLINE) || check(TokenType.EOF)) null else parseExpr()
    expectNewline()
    return ReturnStmt(value, t.line)
  }

  private fun parseBlock(): List<Stmt> {
    expectNewline()
    expect(TokenType.INDENT)
    val stmts = mutableListOf<Stmt>()
    skipNewlines()
    while (!check(TokenType.DEDENT) && !check(TokenType.EOF)) {
      stmts += parseStmt()
      skipNewlines()
    }
    if (check(TokenType.DEDENT)) advance()
    if (stmts.isEmpty()) throw ParseError("empty block", peek().line)
    return stmts
  }

  // --- expressions -----------------------------------------------------------

  private fun parseExpr(): Expr = parseOr()

  private fun parseOr(): Expr {
    var e = parseAnd()
    while (match(TokenType.OR)) {
      val right = parseAnd()
      e = Binary("or", e, right, e.line)
    }
    return e
  }

  private fun parseAnd(): Expr {
    var e = parseNot()
    while (match(TokenType.AND)) {
      val right = parseNot()
      e = Binary("and", e, right, e.line)
    }
    return e
  }

  private fun parseNot(): Expr {
    return if (match(TokenType.NOT)) {
      val v = parseNot()
      Unary("not", v, v.line)
    } else {
      parseCompare()
    }
  }

  private fun parseCompare(): Expr {
    var e = parseAdditive()
    while (true) {
      val op = when (peek().type) {
        TokenType.EQ -> "=="
        TokenType.NEQ -> "!="
        TokenType.LT -> "<"
        TokenType.GT -> ">"
        TokenType.LE -> "<="
        TokenType.GE -> ">="
        else -> break
      }
      advance()
      val right = parseAdditive()
      e = Binary(op, e, right, e.line)
    }
    return e
  }

  private fun parseAdditive(): Expr {
    var e = parseMultiplicative()
    while (true) {
      val op = when (peek().type) {
        TokenType.PLUS -> "+"
        TokenType.MINUS -> "-"
        else -> break
      }
      advance()
      val right = parseMultiplicative()
      e = Binary(op, e, right, e.line)
    }
    return e
  }

  private fun parseMultiplicative(): Expr {
    var e = parseUnary()
    while (true) {
      val op = when (peek().type) {
        TokenType.STAR -> "*"
        TokenType.SLASH -> "/"
        TokenType.PERCENT -> "%"
        else -> break
      }
      advance()
      val right = parseUnary()
      e = Binary(op, e, right, e.line)
    }
    return e
  }

  private fun parseUnary(): Expr {
    if (match(TokenType.MINUS)) {
      val v = parseUnary()
      return Unary("-", v, v.line)
    }
    if (match(TokenType.PLUS)) {
      return parseUnary()
    }
    return parsePostfix()
  }

  private fun parsePostfix(): Expr {
    var e = parsePrimary()
    while (true) {
      when {
        check(TokenType.LPAREN) -> {
          val lp = advance()
          val args = mutableListOf<Expr>()
          if (!check(TokenType.RPAREN)) {
            args += parseExpr()
            while (match(TokenType.COMMA)) args += parseExpr()
          }
          expect(TokenType.RPAREN)
          e = Call(e, args, lp.line)
        }
        check(TokenType.LBRACK) -> {
          val lb = advance()
          val idx = parseExpr()
          expect(TokenType.RBRACK)
          e = Index(e, idx, lb.line)
        }
        else -> return e
      }
    }
  }

  private fun parsePrimary(): Expr {
    val t = peek()
    return when (t.type) {
      TokenType.INT -> { advance(); IntLit(t.intVal, t.line) }
      TokenType.STRING -> { advance(); StrLit(t.strVal, t.line) }
      TokenType.TRUE -> { advance(); BoolLit(true, t.line) }
      TokenType.FALSE -> { advance(); BoolLit(false, t.line) }
      TokenType.NONE -> { advance(); NoneLit(t.line) }
      TokenType.IDENT -> { advance(); Ident(t.lexeme, t.line) }
      TokenType.LPAREN -> {
        advance()
        val e = parseExpr()
        expect(TokenType.RPAREN)
        e
      }
      TokenType.LBRACK -> {
        advance()
        val items = mutableListOf<Expr>()
        if (!check(TokenType.RBRACK)) {
          items += parseExpr()
          while (match(TokenType.COMMA)) {
            if (check(TokenType.RBRACK)) break
            items += parseExpr()
          }
        }
        expect(TokenType.RBRACK)
        ListLit(items, t.line)
      }
      else -> throw ParseError("unexpected token '${t.lexeme}'", t.line)
    }
  }

  // --- helpers ---------------------------------------------------------------

  private fun peek(): Token = tokens[pos]
  private fun advance(): Token = tokens[pos++]
  private fun check(t: TokenType): Boolean = peek().type == t

  private fun match(t: TokenType): Boolean {
    if (check(t)) { advance(); return true }
    return false
  }

  private fun expect(t: TokenType): Token {
    if (!check(t)) throw ParseError("expected $t, got '${peek().lexeme}'", peek().line)
    return advance()
  }

  private fun expectNewline() {
    if (check(TokenType.NEWLINE)) { advance() }
    else if (!check(TokenType.EOF) && !check(TokenType.DEDENT)) {
      throw ParseError("expected newline, got '${peek().lexeme}'", peek().line)
    }
  }

  private fun skipNewlines() {
    while (check(TokenType.NEWLINE)) advance()
  }
}

/** Convenience shortcut: source -> Program. */
fun parseScript(source: String): Program = Parser(Lexer(source).tokenize()).parseProgram()
