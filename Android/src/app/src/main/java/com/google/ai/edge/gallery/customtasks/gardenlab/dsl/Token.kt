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

/** Types the lexer emits. */
enum class TokenType {
  // Single-char
  LPAREN, RPAREN, LBRACK, RBRACK, COMMA, COLON, DOT,
  PLUS, MINUS, STAR, SLASH, PERCENT,
  EQ, NEQ, LT, GT, LE, GE,
  ASSIGN,
  // Keywords
  DEF, IF, ELIF, ELSE, WHILE, FOR, IN, RETURN,
  TRUE, FALSE, NONE, AND, OR, NOT,
  BREAK, CONTINUE, PASS,
  // Layout
  NEWLINE, INDENT, DEDENT, EOF,
  // Literals
  INT, STRING, IDENT,
}

/** A single lexed token. */
data class Token(
  val type: TokenType,
  val lexeme: String,
  val line: Int,
  val intVal: Int = 0,
  val strVal: String = "",
)
