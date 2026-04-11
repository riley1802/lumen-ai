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

/** A problem in the source code. Reported with a line number if we have one. */
class ParseError(message: String, val line: Int = -1) : RuntimeException("line $line: $message")

/** A problem while executing a valid script. */
class ScriptRuntimeError(message: String, val line: Int = -1) :
  RuntimeException("line $line: $message")

/** Raised when the script hit the execution budget — treated as a clean end-of-run. */
class BudgetExceeded(message: String) : RuntimeException(message)
