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
 * Indentation-sensitive lexer for GardenScript.
 *
 * Emits `INDENT` / `DEDENT` / `NEWLINE` like Python so the parser doesn't have to deal with layout.
 * Blank lines and `# comment` lines are skipped without emitting anything. Tabs expand to 8 spaces.
 */
class Lexer(private val source: String) {
  private val tokens = mutableListOf<Token>()
  private var pos = 0
  private var line = 1
  private val indentStack = mutableListOf(0)
  private var atLineStart = true
  private var parenDepth = 0

  private val keywords = mapOf(
    "def" to TokenType.DEF,
    "if" to TokenType.IF,
    "elif" to TokenType.ELIF,
    "else" to TokenType.ELSE,
    "while" to TokenType.WHILE,
    "for" to TokenType.FOR,
    "in" to TokenType.IN,
    "return" to TokenType.RETURN,
    "True" to TokenType.TRUE,
    "False" to TokenType.FALSE,
    "None" to TokenType.NONE,
    "and" to TokenType.AND,
    "or" to TokenType.OR,
    "not" to TokenType.NOT,
    "break" to TokenType.BREAK,
    "continue" to TokenType.CONTINUE,
    "pass" to TokenType.PASS,
  )

  fun tokenize(): List<Token> {
    while (!eof()) {
      if (atLineStart && parenDepth == 0) {
        handleLineStart()
        if (eof()) break
      }
      val c = peek()
      when {
        c == '\n' -> {
          advance()
          if (parenDepth == 0) {
            if (tokens.isNotEmpty() && tokens.last().type != TokenType.NEWLINE) {
              tokens += Token(TokenType.NEWLINE, "\n", line)
            }
            line += 1
            atLineStart = true
          } else {
            line += 1
          }
        }
        c == '#' -> {
          while (!eof() && peek() != '\n') advance()
        }
        c == ' ' || c == '\t' || c == '\r' -> advance()
        c.isDigit() -> readNumber()
        c == '"' || c == '\'' -> readString(c)
        c.isLetter() || c == '_' -> readIdent()
        else -> readOperator()
      }
    }
    // Close any remaining dedents.
    if (tokens.isNotEmpty() && tokens.last().type != TokenType.NEWLINE) {
      tokens += Token(TokenType.NEWLINE, "\n", line)
    }
    while (indentStack.size > 1) {
      indentStack.removeAt(indentStack.size - 1)
      tokens += Token(TokenType.DEDENT, "", line)
    }
    tokens += Token(TokenType.EOF, "", line)
    return tokens
  }

  private fun handleLineStart() {
    var width = 0
    while (!eof()) {
      val c = peek()
      if (c == ' ') { width += 1; advance() }
      else if (c == '\t') { width += 8; advance() }
      else break
    }
    // Blank / comment line — don't emit INDENT/DEDENT for it.
    if (eof() || peek() == '\n' || peek() == '#') return
    atLineStart = false
    val cur = indentStack.last()
    if (width > cur) {
      indentStack += width
      tokens += Token(TokenType.INDENT, "", line)
    } else {
      while (indentStack.size > 1 && indentStack.last() > width) {
        indentStack.removeAt(indentStack.size - 1)
        tokens += Token(TokenType.DEDENT, "", line)
      }
      if (indentStack.last() != width) {
        throw ParseError("inconsistent indentation", line)
      }
    }
  }

  private fun readNumber() {
    val start = pos
    while (!eof() && peek().isDigit()) advance()
    val lex = source.substring(start, pos)
    tokens += Token(TokenType.INT, lex, line, intVal = lex.toInt())
  }

  private fun readString(quote: Char) {
    advance() // opening quote
    val sb = StringBuilder()
    while (!eof() && peek() != quote) {
      val c = peek()
      if (c == '\\' && pos + 1 < source.length) {
        advance()
        when (val esc = peek()) {
          'n' -> sb.append('\n')
          't' -> sb.append('\t')
          '"' -> sb.append('"')
          '\'' -> sb.append('\'')
          '\\' -> sb.append('\\')
          else -> sb.append(esc)
        }
        advance()
      } else {
        sb.append(c)
        advance()
      }
    }
    if (eof()) throw ParseError("unterminated string", line)
    advance() // closing quote
    tokens += Token(TokenType.STRING, sb.toString(), line, strVal = sb.toString())
  }

  private fun readIdent() {
    val start = pos
    while (!eof() && (peek().isLetterOrDigit() || peek() == '_')) advance()
    val lex = source.substring(start, pos)
    val type = keywords[lex] ?: TokenType.IDENT
    tokens += Token(type, lex, line)
  }

  private fun readOperator() {
    val c = advance()
    fun add(t: TokenType) { tokens += Token(t, c.toString(), line) }
    fun peek2(): Char? = if (pos < source.length) source[pos] else null
    when (c) {
      '(' -> { parenDepth += 1; add(TokenType.LPAREN) }
      ')' -> { parenDepth = (parenDepth - 1).coerceAtLeast(0); add(TokenType.RPAREN) }
      '[' -> { parenDepth += 1; add(TokenType.LBRACK) }
      ']' -> { parenDepth = (parenDepth - 1).coerceAtLeast(0); add(TokenType.RBRACK) }
      ',' -> add(TokenType.COMMA)
      ':' -> add(TokenType.COLON)
      '.' -> add(TokenType.DOT)
      '+' -> add(TokenType.PLUS)
      '-' -> add(TokenType.MINUS)
      '*' -> add(TokenType.STAR)
      '/' -> add(TokenType.SLASH)
      '%' -> add(TokenType.PERCENT)
      '=' -> if (peek2() == '=') { advance(); tokens += Token(TokenType.EQ, "==", line) } else add(TokenType.ASSIGN)
      '!' -> if (peek2() == '=') { advance(); tokens += Token(TokenType.NEQ, "!=", line) } else throw ParseError("unexpected '!'", line)
      '<' -> if (peek2() == '=') { advance(); tokens += Token(TokenType.LE, "<=", line) } else add(TokenType.LT)
      '>' -> if (peek2() == '=') { advance(); tokens += Token(TokenType.GE, ">=", line) } else add(TokenType.GT)
      else -> throw ParseError("unexpected character '$c'", line)
    }
  }

  private fun eof(): Boolean = pos >= source.length
  private fun peek(): Char = source[pos]
  private fun advance(): Char = source[pos++]
}
