# Exception logging — end-to-end scenarios

*Generated from the tests, do not edit by hand. To regenerate, run `mvn -o test -Dtest=ExceptionLoggingScenariosTest` in `mango4j-logging`, then `python3 tools/generate_exception_logging_scenarios.py` in `mango4j-spring-logging`.*

Generated from `ExceptionLoggingScenariosTest` (`mango4j-spring-logging`), which writes each scenario's captured output to `target/scenario-output/`. Each scenario runs the real aspect delegate, the real `DiagnosticContextLogger` and the real level strategy; the output of each scenario is what the real `DefaultLoggerAdapter` and the real `MapLoggerAdapter` log for it. Each **Setup** is the annotated method(s) the scenario runs, taken from the test fixtures (a parent `void parent()` calls `child()`; a global-rules scenario shows the `ExceptionDetailRules` bean).

About the output:

- **`DefaultLoggerAdapter`** logs one line: the JSON, then `: ` and the log message. It is shown on one line, as it is logged. When there is no log message the line ends in `: `.
- **`MapLoggerAdapter`** logs the same log message and hands the fields to the logger as structured arguments; they are shown here as JSON, as a JSON encoder writes them. It adds the `logId` from the MDC (a random UUID in real logs, fixed here) and leaves out `ts`, `correlationid` and `url`.
- Timestamps and response times are fixed. `stacktrace` is an object (`exception`, `message`, `frames`, and with CAUSE a nested `cause` of the same shape); frames are shortened to the first one per exception here, a real log has all of them.

**60 scenarios — 60 passed, 0 failed.**

Two behaviours worth knowing, both visible below:

- The log message is the message of the first exception in the entry whose detail includes `MESSAGE`; it is not joined with the others. With no `MESSAGE` it is empty, so the message never reaches the log text unless `MESSAGE` is selected.
- A child with `@LoggableMethod(logException = {})` that propagates through a plain parent leaves **no log entry at all** (the child logs nothing by choice; the parent skips the same instance).
- When a parent opts in with `@OnException`, the exception is recorded on both items (two `exception` nodes).


## 1. `singleMethod_default_logsMessageCauseAndStackTrace` — ✅

**Setup:**

```java
@LoggableMethod
void call() {
    throw new IllegalStateException("boom", new IllegalArgumentException("inner"));
}
```

**Expected:** One ERROR entry; the log message is `boom`. `exception` has the `class` and the `message` (`boom`); `stacktrace` is an object (`exception`, `message`, `frames`) with the cause nested inside it as `stacktrace.cause`, which has the same shape. There is no top-level `cause`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","exception":{"class":"java.lang.IllegalStateException","message":"boom"},"stacktrace":{"exception":"java.lang.IllegalStateException","message":"boom","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalArgumentException","message":"inner","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"singleMethod_default_logsMessageCauseAndStackTrace","file":"ExceptionLoggingScenariosTest.java","line":492}]}},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "exception": {
    "class": "java.lang.IllegalStateException",
    "message": "boom"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "message": "boom",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalArgumentException",
      "message": "inner",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "singleMethod_default_logsMessageCauseAndStackTrace",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 492
        }
      ]
    }
  },
  "responsetime": 0
}
```

## 2. `singleMethod_emptyDetail_logsNothing` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
void call() {
    throw new IllegalStateException("boom");
}
```

**Expected:** Nothing logged. The exception still propagates to the caller.

**Log output:**

(nothing logged)

## 3. `singleMethod_classNameOnly_noMessageNoStackTrace` — ✅

**Setup:**

```java
@LoggableMethod(logException = {CLASS_NAME})
void call() {
    throw new IllegalStateException("boom-secret");
}
```

**Expected:** `exception` has only the `class`; the message text and the stack trace are absent.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"ClassNameOnly.call","exception":{"class":"java.lang.IllegalStateException"},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "ClassNameOnly.call",
  "exception": {
    "class": "java.lang.IllegalStateException"
  },
  "responsetime": 0
}
```

## 4. `singleMethod_messageOnly_noCauseNoStackTrace` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE})
void call() {
    throw new IllegalStateException("boom", new IllegalArgumentException("inner"));
}
```

**Expected:** `exception` has only the `message` (`boom`); the class, the cause and the stack trace are absent.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageOnly.call","exception":{"message":"boom"},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageOnly.call",
  "exception": {
    "message": "boom"
  },
  "responsetime": 0
}
```

## 5. `singleMethod_stackTraceOnly_stackTraceWithoutExceptionNode` — ✅

**Setup:**

```java
@LoggableMethod(logException = {STACK_TRACE})
void call() {
    throw new IllegalStateException("boom");
}
```

**Expected:** `stacktrace` has the exception class and its `frames` but no `message` (MESSAGE is not selected); there is no `exception` node (neither CLASS_NAME nor MESSAGE is selected).

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"StackTraceOnly.call","stacktrace":{"exception":"java.lang.IllegalStateException","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}]},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "StackTraceOnly.call",
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ]
  },
  "responsetime": 0
}
```

## 6. `singleMethod_stackTraceOnly_neverLeaksMessagesFromTheExceptionOrItsCauses` — ✅

**Setup:**

```java
@LoggableMethod(logException = {STACK_TRACE})
void call() {
    throw new IllegalStateException("outer-LEAKA", new IllegalArgumentException("inner-LEAKB"));
}
```

**Expected:** `stacktrace` has the exception class and frames only: no `message` and no nested `cause` (CAUSE is not selected). Neither message appears anywhere.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"StackTraceOnly.call","stacktrace":{"exception":"java.lang.IllegalStateException","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}]},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "StackTraceOnly.call",
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ]
  },
  "responsetime": 0
}
```

## 7. `singleMethod_messageAndStackTrace_messageShownInTraceAndException` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE, STACK_TRACE})
void call() {
    throw new IllegalStateException("boom-MSG", new IllegalArgumentException("inner-MSG"));
}
```

**Expected:** `exception.message` and `stacktrace.message` are both `boom-MSG` (there is no `exception.class`, CLASS_NAME is not selected), and there is no nested cause: CAUSE is not selected.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageAndStackTrace.call","exception":{"message":"boom-MSG"},"stacktrace":{"exception":"java.lang.IllegalStateException","message":"boom-MSG","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}]},"responsetime":0}: boom-MSG
```

**`MapLoggerAdapter`**, the log message is `boom-MSG` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageAndStackTrace.call",
  "exception": {
    "message": "boom-MSG"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "message": "boom-MSG",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ]
  },
  "responsetime": 0
}
```

## 8. `singleMethod_messageCauseAndStackTrace_causeNodeHasMessageAndOwnTrace` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
void call() {
    throw new IllegalStateException("boom-MSG", new IllegalArgumentException("inner-MSG"));
}
```

**Expected:** `exception` has only the `message`. `stacktrace` has `exception`, `message` and `frames`, with the cause nested as `stacktrace.cause` (its own `exception`, `message` and `frames`).

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageCauseAndStackTrace.call","exception":{"message":"boom-MSG"},"stacktrace":{"exception":"java.lang.IllegalStateException","message":"boom-MSG","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalArgumentException","message":"inner-MSG","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"singleMethod_messageCauseAndStackTrace_causeNodeHasMessageAndOwnTrace","file":"ExceptionLoggingScenariosTest.java","line":557}]}},"responsetime":0}: boom-MSG
```

**`MapLoggerAdapter`**, the log message is `boom-MSG` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageCauseAndStackTrace.call",
  "exception": {
    "message": "boom-MSG"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "message": "boom-MSG",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalArgumentException",
      "message": "inner-MSG",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "singleMethod_messageCauseAndStackTrace_causeNodeHasMessageAndOwnTrace",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 557
        }
      ]
    }
  },
  "responsetime": 0
}
```

## 9. `singleMethod_causeAndStackTrace_causeNodeHasClassNamesOnly` — ✅

**Setup:**

```java
@LoggableMethod(logException = {CAUSE, STACK_TRACE})
void call() {
    throw new IllegalStateException("boom-MSG", new IllegalArgumentException("inner-MSG"));
}
```

**Expected:** The top `stacktrace` and the nested `cause` both have `exception` and `frames` but no `message`; no message appears anywhere.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"CauseAndStackTrace.call","stacktrace":{"exception":"java.lang.IllegalStateException","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalArgumentException","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"singleMethod_causeAndStackTrace_causeNodeHasClassNamesOnly","file":"ExceptionLoggingScenariosTest.java","line":569}]}},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "CauseAndStackTrace.call",
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalArgumentException",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "singleMethod_causeAndStackTrace_causeNodeHasClassNamesOnly",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 569
        }
      ]
    }
  },
  "responsetime": 0
}
```

## 10. `singleMethod_classNameAndStackTrace_traceHasNoMessages` — ✅

**Setup:**

```java
@LoggableMethod(logException = {CLASS_NAME, STACK_TRACE})
void call() {
    throw new IllegalStateException("boom-MSG", new IllegalArgumentException("inner-MSG"));
}
```

**Expected:** `exception.class` is the class name; `stacktrace` has the class and frames, with no `message` and no nested cause (CAUSE is not selected).

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"ClassNameAndStackTrace.call","exception":{"class":"java.lang.IllegalStateException"},"stacktrace":{"exception":"java.lang.IllegalStateException","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}]},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "ClassNameAndStackTrace.call",
  "exception": {
    "class": "java.lang.IllegalStateException"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ]
  },
  "responsetime": 0
}
```

## 11. `cause_messageAndCause_causeIsNestedInTheStackTraceWithItsOwnMessage` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
void call() {
    throw new IllegalStateException("boom", new IllegalArgumentException("inner"));
}
```

**Expected:** `exception.message` is `boom`. The cause is nested inside the stack trace (`stacktrace.cause`) with its `exception`, `message` (`inner`) and `frames`; there is no top-level `cause`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"ReasonCauseStackTrace.call","exception":{"message":"boom"},"stacktrace":{"exception":"java.lang.IllegalStateException","message":"boom","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalArgumentException","message":"inner","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_messageAndCause_causeIsNestedInTheStackTraceWithItsOwnMessage","file":"ExceptionLoggingScenariosTest.java","line":588}]}},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "ReasonCauseStackTrace.call",
  "exception": {
    "message": "boom"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "message": "boom",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalArgumentException",
      "message": "inner",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "cause_messageAndCause_causeIsNestedInTheStackTraceWithItsOwnMessage",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 588
        }
      ]
    }
  },
  "responsetime": 0
}
```

## 12. `cause_withoutStackTrace_doesNothing` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE, CAUSE})
void call() {
    throw new IllegalStateException("boom", new IllegalArgumentException("inner"));
}
```

**Expected:** CAUSE only adds to STACK_TRACE: without it nothing about the cause is logged. `exception.message` is just `boom`; there is no `stacktrace` and no `cause`, and `inner` appears nowhere.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"ReasonAndCause.call","exception":{"message":"boom"},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "ReasonAndCause.call",
  "exception": {
    "message": "boom"
  },
  "responsetime": 0
}
```

## 13. `cause_chainOfThreeExceptions_nestedOneInsideTheOther` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
void call() {
    throw new IllegalStateException("outer", new IllegalArgumentException("middle", new IOException("inner")));
}
```

**Expected:** `exception.message` is outer; `stacktrace.cause.message` is middle; `stacktrace.cause.cause.message` is inner. Each cause is nested inside its parent's trace.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageAndCause.call","exception":{"message":"outer"},"stacktrace":{"exception":"java.lang.IllegalStateException","message":"outer","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalArgumentException","message":"middle","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_chainOfThreeExceptions_nestedOneInsideTheOther","file":"ExceptionLoggingScenariosTest.java","line":609}],"cause":{"exception":"java.io.IOException","message":"inner","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_chainOfThreeExceptions_nestedOneInsideTheOther","file":"ExceptionLoggingScenariosTest.java","line":609}]}}},"responsetime":0}: outer
```

**`MapLoggerAdapter`**, the log message is `outer` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageAndCause.call",
  "exception": {
    "message": "outer"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "message": "outer",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalArgumentException",
      "message": "middle",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "cause_chainOfThreeExceptions_nestedOneInsideTheOther",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 609
        }
      ],
      "cause": {
        "exception": "java.io.IOException",
        "message": "inner",
        "frames": [
          {
            "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
            "method": "cause_chainOfThreeExceptions_nestedOneInsideTheOther",
            "file": "ExceptionLoggingScenariosTest.java",
            "line": 609
          }
        ]
      }
    }
  },
  "responsetime": 0
}
```

## 14. `cause_causeWithoutMessage_exceptionHasNoMessage` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
void call() {
    throw new IllegalStateException("boom", new IllegalArgumentException());
}
```

**Expected:** The nested cause has `exception` `java.lang.IllegalArgumentException` and no `message`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageAndCause.call","exception":{"message":"boom"},"stacktrace":{"exception":"java.lang.IllegalStateException","message":"boom","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalArgumentException","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_causeWithoutMessage_exceptionHasNoMessage","file":"ExceptionLoggingScenariosTest.java","line":621}]}},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageAndCause.call",
  "exception": {
    "message": "boom"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "message": "boom",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalArgumentException",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "cause_causeWithoutMessage_exceptionHasNoMessage",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 621
        }
      ]
    }
  },
  "responsetime": 0
}
```

## 15. `cause_selectedButExceptionHasNoCause_nothingAppended` — ✅

**Setup:**

```java
@LoggableMethod
void call() {
    throw new IllegalStateException("boom");
}
```

**Expected:** `exception.message` is just `boom`; `stacktrace` has no `cause`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","exception":{"class":"java.lang.IllegalStateException","message":"boom"},"stacktrace":{"exception":"java.lang.IllegalStateException","message":"boom","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}]},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "exception": {
    "class": "java.lang.IllegalStateException",
    "message": "boom"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "message": "boom",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ]
  },
  "responsetime": 0
}
```

## 16. `cause_defaultDetail_causeNodeHasItsOwnStackTrace` — ✅

**Setup:**

```java
@LoggableMethod
void call() {
    throw new IllegalStateException("boom", new IllegalArgumentException("inner"));
}
```

**Expected:** The top `stacktrace` has no `Caused by` entries; `stacktrace.cause` has its own `exception`, `message` (`inner`) and `frames`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","exception":{"class":"java.lang.IllegalStateException","message":"boom"},"stacktrace":{"exception":"java.lang.IllegalStateException","message":"boom","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalArgumentException","message":"inner","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_defaultDetail_causeNodeHasItsOwnStackTrace","file":"ExceptionLoggingScenariosTest.java","line":637}]}},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "exception": {
    "class": "java.lang.IllegalStateException",
    "message": "boom"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "message": "boom",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalArgumentException",
      "message": "inner",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "cause_defaultDetail_causeNodeHasItsOwnStackTrace",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 637
        }
      ]
    }
  },
  "responsetime": 0
}
```

## 17. `cause_deepChainWithStackTraceOnly_eachCauseIsNestedInItsParentsTrace` — ✅

**Setup:**

```java
@LoggableMethod(logException = {CAUSE, STACK_TRACE})
void call() {
    throw new IllegalStateException("outer", new IllegalArgumentException("middle", new IOException("inner")));
}
```

**Expected:** Each level is a `cause` object inside its parent, with `exception` and `frames` but no `message`; none of the messages appear.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"CauseAndStackTrace.call","stacktrace":{"exception":"java.lang.IllegalStateException","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalArgumentException","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_deepChainWithStackTraceOnly_eachCauseIsNestedInItsParentsTrace","file":"ExceptionLoggingScenariosTest.java","line":646}],"cause":{"exception":"java.io.IOException","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_deepChainWithStackTraceOnly_eachCauseIsNestedInItsParentsTrace","file":"ExceptionLoggingScenariosTest.java","line":646}]}}},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "CauseAndStackTrace.call",
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalArgumentException",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "cause_deepChainWithStackTraceOnly_eachCauseIsNestedInItsParentsTrace",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 646
        }
      ],
      "cause": {
        "exception": "java.io.IOException",
        "frames": [
          {
            "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
            "method": "cause_deepChainWithStackTraceOnly_eachCauseIsNestedInItsParentsTrace",
            "file": "ExceptionLoggingScenariosTest.java",
            "line": 646
          }
        ]
      }
    }
  },
  "responsetime": 0
}
```

## 18. `cause_depthLimit_onlyFiveNestedLevels` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
void call() {
    throw new RuntimeException("level-0", new RuntimeException("level-1", /* levels 2-6 */ new RuntimeException("level-7")));
}
```

**Expected:** The causes nest five deep (`level-1` … `level-5`); `level-6` and `level-7` are not logged.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"ReasonCauseStackTrace.call","exception":{"message":"level-0"},"stacktrace":{"exception":"java.lang.RuntimeException","message":"level-0","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.RuntimeException","message":"level-1","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_depthLimit_onlyFiveNestedLevels","file":"ExceptionLoggingScenariosTest.java","line":660}],"cause":{"exception":"java.lang.RuntimeException","message":"level-2","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_depthLimit_onlyFiveNestedLevels","file":"ExceptionLoggingScenariosTest.java","line":660}],"cause":{"exception":"java.lang.RuntimeException","message":"level-3","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_depthLimit_onlyFiveNestedLevels","file":"ExceptionLoggingScenariosTest.java","line":660}],"cause":{"exception":"java.lang.RuntimeException","message":"level-4","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_depthLimit_onlyFiveNestedLevels","file":"ExceptionLoggingScenariosTest.java","line":660}],"cause":{"exception":"java.lang.RuntimeException","message":"level-5","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"cause_depthLimit_onlyFiveNestedLevels","file":"ExceptionLoggingScenariosTest.java","line":660}]}}}}}},"responsetime":0}: level-0
```

**`MapLoggerAdapter`**, the log message is `level-0` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "ReasonCauseStackTrace.call",
  "exception": {
    "message": "level-0"
  },
  "stacktrace": {
    "exception": "java.lang.RuntimeException",
    "message": "level-0",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.RuntimeException",
      "message": "level-1",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "cause_depthLimit_onlyFiveNestedLevels",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 660
        }
      ],
      "cause": {
        "exception": "java.lang.RuntimeException",
        "message": "level-2",
        "frames": [
          {
            "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
            "method": "cause_depthLimit_onlyFiveNestedLevels",
            "file": "ExceptionLoggingScenariosTest.java",
            "line": 660
          }
        ],
        "cause": {
          "exception": "java.lang.RuntimeException",
          "message": "level-3",
          "frames": [
            {
              "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
              "method": "cause_depthLimit_onlyFiveNestedLevels",
              "file": "ExceptionLoggingScenariosTest.java",
              "line": 660
            }
          ],
          "cause": {
            "exception": "java.lang.RuntimeException",
            "message": "level-4",
            "frames": [
              {
                "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
                "method": "cause_depthLimit_onlyFiveNestedLevels",
                "file": "ExceptionLoggingScenariosTest.java",
                "line": 660
              }
            ],
            "cause": {
              "exception": "java.lang.RuntimeException",
              "message": "level-5",
              "frames": [
                {
                  "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
                  "method": "cause_depthLimit_onlyFiveNestedLevels",
                  "file": "ExceptionLoggingScenariosTest.java",
                  "line": 660
                }
              ]
            }
          }
        }
      }
    }
  },
  "responsetime": 0
}
```

## 19. `loggableClassChain_default_exceptionNodeIsOnlyForTheThrownExceptionAndIsMasked` — ✅

**Setup:**

```java
@LoggableMethod
void call() {
    throw new PaymentDeclinedException("Payment declined for order 1042", "1042", "4111111111111111", "05",
        new AccountLockedException("Account locked after 5 failed attempts", "ACC-77889900", 5,
            new IOException("Connection reset")));
}
```

**Expected:** `exception` is only for the thrown `PaymentDeclinedException` (`class`, `message` and the fields, card masked as `4111********1111`). The causes, nested in `stacktrace.cause`, have `exception` (just the class name), `message` and `frames` but no `@LoggableField` values. The raw card number, the account number and `failedAttempts` appear nowhere.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","exception":{"class":"ie.bitstep.mango.spring.logging.test.data.PaymentDeclinedException","message":"Payment declined for order 1042","orderId":"1042","cardNumber":"4111********1111","declineCode":"05"},"stacktrace":{"exception":"ie.bitstep.mango.spring.logging.test.data.PaymentDeclinedException","message":"Payment declined for order 1042","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"ie.bitstep.mango.spring.logging.test.data.AccountLockedException","message":"Account locked after 5 failed attempts","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"declinedBecauseLocked","file":"ExceptionLoggingScenariosTest.java","line":679}],"cause":{"exception":"java.io.IOException","message":"Connection reset","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"declinedBecauseLocked","file":"ExceptionLoggingScenariosTest.java","line":679}]}}},"responsetime":0}: Payment declined for order 1042
```

**`MapLoggerAdapter`**, the log message is `Payment declined for order 1042` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "exception": {
    "class": "ie.bitstep.mango.spring.logging.test.data.PaymentDeclinedException",
    "message": "Payment declined for order 1042",
    "orderId": "1042",
    "cardNumber": "4111********1111",
    "declineCode": "05"
  },
  "stacktrace": {
    "exception": "ie.bitstep.mango.spring.logging.test.data.PaymentDeclinedException",
    "message": "Payment declined for order 1042",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "ie.bitstep.mango.spring.logging.test.data.AccountLockedException",
      "message": "Account locked after 5 failed attempts",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "declinedBecauseLocked",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 679
        }
      ],
      "cause": {
        "exception": "java.io.IOException",
        "message": "Connection reset",
        "frames": [
          {
            "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
            "method": "declinedBecauseLocked",
            "file": "ExceptionLoggingScenariosTest.java",
            "line": 679
          }
        ]
      }
    }
  },
  "responsetime": 0
}
```

## 20. `loggableClassException_exceptionAndCauseWithoutStackTrace_noCauseIsLogged` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE, EXCEPTION, CAUSE})
void call() {
    throw new PaymentDeclinedException("Payment declined for order 1042", "1042", "4111111111111111", "05",
        new AccountLockedException("Account locked after 5 failed attempts", "ACC-77889900", 5,
            new IOException("Connection reset")));
}
```

**Expected:** `exception` with the `message` and the masked fields only. CAUSE has no effect without STACK_TRACE, so no cause (and no stack trace) is logged.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"ReasonExceptionCause.call","exception":{"message":"Payment declined for order 1042","orderId":"1042","cardNumber":"4111********1111","declineCode":"05"},"responsetime":0}: Payment declined for order 1042
```

**`MapLoggerAdapter`**, the log message is `Payment declined for order 1042` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "ReasonExceptionCause.call",
  "exception": {
    "message": "Payment declined for order 1042",
    "orderId": "1042",
    "cardNumber": "4111********1111",
    "declineCode": "05"
  },
  "responsetime": 0
}
```

## 21. `singleMethod_messageAndCause_causeIsNestedInTheStackTrace` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
void call() {
    throw new IllegalStateException("boom", new IllegalArgumentException("inner"));
}
```

**Expected:** `exception.message` is `boom` (no `; Cause:` suffix); the cause is `stacktrace.cause` with `message` `inner` and its own frames.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageAndCause.call","exception":{"message":"boom"},"stacktrace":{"exception":"java.lang.IllegalStateException","message":"boom","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalArgumentException","message":"inner","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"singleMethod_messageAndCause_causeIsNestedInTheStackTrace","file":"ExceptionLoggingScenariosTest.java","line":709}]}},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageAndCause.call",
  "exception": {
    "message": "boom"
  },
  "stacktrace": {
    "exception": "java.lang.IllegalStateException",
    "message": "boom",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalArgumentException",
      "message": "inner",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "singleMethod_messageAndCause_causeIsNestedInTheStackTrace",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 709
        }
      ]
    }
  },
  "responsetime": 0
}
```

## 22. `precedence_onExceptionOverridesLogException` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE})
@OnException(type = IOException.class, detail = {CLASS_NAME})
void call() {
    throw new IOException("disk-secret");
}
```

**Expected:** Class name only; the message text is absent.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionClassNameForIo.call","exception":{"class":"java.io.IOException"},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionClassNameForIo.call",
  "exception": {
    "class": "java.io.IOException"
  },
  "responsetime": 0
}
```

## 23. `precedence_onExceptionNotMatching_fallsBackToLogException` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE})
@OnException(type = IOException.class, detail = {CLASS_NAME})
void call() {
    throw new IllegalStateException("boom");
}
```

**Expected:** Falls back to `@LoggableMethod(logException = {MESSAGE})`: message `boom`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionClassNameForIo.call","exception":{"message":"boom"},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionClassNameForIo.call",
  "exception": {
    "message": "boom"
  },
  "responsetime": 0
}
```

## 24. `precedence_globalRuleOverridesLogException` — ✅

**Setup:**

```java
// ExceptionDetailStrategy bean (global rules)
ExceptionDetailRules.builder()
    .on(IllegalStateException.class, CLASS_NAME)
    .build();

@LoggableMethod
void call() {
    throw new IllegalStateException("boom-secret");
}
```

**Expected:** Class name only; message and stack trace absent.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","exception":{"class":"java.lang.IllegalStateException"},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "exception": {
    "class": "java.lang.IllegalStateException"
  },
  "responsetime": 0
}
```

## 25. `precedence_globalRuleWithNoDetail_logsNothing` — ✅

**Setup:**

```java
// ExceptionDetailStrategy bean (global rules)
ExceptionDetailRules.builder()
    .on(IllegalStateException.class)
    .build();

@LoggableMethod
void call() {
    throw new IllegalStateException("boom");
}
```

**Expected:** Nothing logged.

**Log output:**

(nothing logged)

## 26. `precedence_globalRuleNotMatching_fallsBackToLogException` — ✅

**Setup:**

```java
// ExceptionDetailStrategy bean (global rules)
ExceptionDetailRules.builder()
    .on(IOException.class, CLASS_NAME)
    .build();

@LoggableMethod(logException = {MESSAGE})
void call() {
    throw new IllegalStateException("boom");
}
```

**Expected:** Falls back to the method: message `boom`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageOnly.call","exception":{"message":"boom"},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageOnly.call",
  "exception": {
    "message": "boom"
  },
  "responsetime": 0
}
```

## 27. `precedence_onExceptionOverridesGlobalRule` — ✅

**Setup:**

```java
// ExceptionDetailStrategy bean (global rules)
ExceptionDetailRules.builder()
    .on(IOException.class)
    .build();

@LoggableMethod(logException = {MESSAGE})
@OnException(type = IOException.class, detail = {CLASS_NAME})
void call() {
    throw new IOException("disk");
}
```

**Expected:** `@OnException` wins: class name is logged.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionClassNameForIo.call","exception":{"class":"java.io.IOException"},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionClassNameForIo.call",
  "exception": {
    "class": "java.io.IOException"
  },
  "responsetime": 0
}
```

## 28. `onException_emptyDetail_logsNothingForTheMatchingType` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = IllegalStateException.class, detail = {})
void call() {
    throw new IllegalStateException("boom");
}
```

**Expected:** Nothing logged: the rule's empty detail applies to `IllegalStateException`.

**Log output:**

(nothing logged)

## 29. `onException_typeArray_ruleAppliesToEveryListedType` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = {IOException.class, IllegalStateException.class}, detail = {CLASS_NAME})
void call() {
    throw new IllegalStateException("boom-MSG");
}
```

**Expected:** Class name only (`java.lang.IllegalStateException`); `boom-MSG` and the stack trace are absent. The `type` array lists two types and either one matches.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionTypeArray.call","exception":{"class":"java.lang.IllegalStateException"},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionTypeArray.call",
  "exception": {
    "class": "java.lang.IllegalStateException"
  },
  "responsetime": 0
}
```

## 30. `onException_defaultType_matchesAnyException` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(detail = {MESSAGE})
void call() {
    throw new IOException("disk full");
}
```

**Expected:** `type` defaults to `Throwable`, so the rule matches `IOException`: `exception.message` is `disk full`, overriding `logException = {}`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionCatchAll.call","exception":{"message":"disk full"},"responsetime":0}: disk full
```

**`MapLoggerAdapter`**, the log message is `disk full` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionCatchAll.call",
  "exception": {
    "message": "disk full"
  },
  "responsetime": 0
}
```

## 31. `onException_repeated_mostSpecificRuleWins_broadRuleDeclaredFirst` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = RuntimeException.class, detail = {CLASS_NAME})
@OnException(type = IllegalStateException.class, detail = {MESSAGE})
void call() {
    throw new IllegalStateException("boom-MSG");
}
```

**Expected:** The most specific rule wins, not the first one declared: the broad `RuntimeException` rule is written first, but the `IllegalStateException` rule is the closer match, so the message `boom-MSG` is logged.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionBroadRuleFirst.call","exception":{"message":"boom-MSG"},"responsetime":0}: boom-MSG
```

**`MapLoggerAdapter`**, the log message is `boom-MSG` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionBroadRuleFirst.call",
  "exception": {
    "message": "boom-MSG"
  },
  "responsetime": 0
}
```

## 32. `onException_repeated_mostSpecificRuleWins_specificRuleDeclaredFirst` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = IllegalStateException.class, detail = {MESSAGE})
@OnException(type = RuntimeException.class, detail = {CLASS_NAME})
void call() {
    throw new IllegalStateException("boom-MSG");
}
```

**Expected:** The same rules written the other way round give the same result: the `IllegalStateException` rule wins, message `boom-MSG`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionSpecificRuleFirst.call","exception":{"message":"boom-MSG"},"responsetime":0}: boom-MSG
```

**`MapLoggerAdapter`**, the log message is `boom-MSG` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionSpecificRuleFirst.call",
  "exception": {
    "message": "boom-MSG"
  },
  "responsetime": 0
}
```

## 33. `onException_repeated_theBroaderRuleStillAppliesToOtherSubclasses` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = RuntimeException.class, detail = {CLASS_NAME})
@OnException(type = IllegalStateException.class, detail = {MESSAGE})
void call() {
    throw new IllegalArgumentException("boom-MSG");
}
```

**Expected:** For an `IllegalArgumentException` only the `RuntimeException` rule matches, so the broader rule still applies to the other subclasses: class name only.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionBroadRuleFirst.call","exception":{"class":"java.lang.IllegalArgumentException"},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionBroadRuleFirst.call",
  "exception": {
    "class": "java.lang.IllegalArgumentException"
  },
  "responsetime": 0
}
```

## 34. `onException_nearestSuperclassRuleWins_amongSeveralRegardlessOfOrder` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(type = Exception.class, detail = {MESSAGE, STACK_TRACE})
@OnException(type = Throwable.class, detail = {CLASS_NAME})
@OnException(type = RuntimeException.class, detail = {MESSAGE})
void call() {
    throw new PaymentException("card declined");
}
```

**Expected:** Rules for `Exception`, `Throwable` and `RuntimeException`, written in that order: `PaymentException` extends `RuntimeException`, so the nearest superclass rule applies (`exception.message` only, no stack trace), not the `Exception` rule that is written first.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionNearestSuperclass.call","exception":{"message":"card declined"},"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionNearestSuperclass.call",
  "exception": {
    "message": "card declined"
  },
  "responsetime": 0
}
```

## 35. `onException_exactClassRuleBeatsAnyRuleForASuperclass` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(type = RuntimeException.class, detail = {CLASS_NAME})
@OnException(type = PaymentException.class, detail = {MESSAGE})
void call() {
    throw new PaymentException("card declined");
}
```

**Expected:** A rule for the exact class `PaymentException` beats the rule for `RuntimeException`: the message `card declined` is logged, not the class name.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionExactClass.call","exception":{"message":"card declined"},"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionExactClass.call",
  "exception": {
    "message": "card declined"
  },
  "responsetime": 0
}
```

## 36. `precedence_globalRules_mostSpecificTypeWins_whateverOrder` — ✅

**Setup:**

```java
// ExceptionDetailStrategy bean (global rules)
ExceptionDetailRules.builder()
    .on(RuntimeException.class, CLASS_NAME)
    .on(IllegalStateException.class, MESSAGE)
    .build();

@LoggableMethod
void call() {
    throw new IllegalStateException("boom-MSG");
}
```

**Expected:** Global rules also use the most specific match: `IllegalStateException` is declared after `RuntimeException`, but it wins, so the message `boom-MSG` is logged.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","exception":{"message":"boom-MSG"},"responsetime":0}: boom-MSG
```

**`MapLoggerAdapter`**, the log message is `boom-MSG` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "exception": {
    "message": "boom-MSG"
  },
  "responsetime": 0
}
```

## 37. `onException_ruleForASuperclass_matchesSubclasses` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(type = RuntimeException.class, detail = {MESSAGE})
void call() {
    throw new PaymentException("card declined");
}
```

**Expected:** `PaymentException` is a subclass of `RuntimeException`, so the rule matches: message `card declined`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionSuperclassRule.call","exception":{"message":"card declined"},"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionSuperclassRule.call",
  "exception": {
    "message": "card declined"
  },
  "responsetime": 0
}
```

## 38. `onException_fullDetail_messageCauseNodeAndStackTraces` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(type = IOException.class, detail = {MESSAGE, CAUSE, STACK_TRACE})
void call() {
    throw new IOException("disk full", new IllegalStateException("device lost"));
}
```

**Expected:** `exception.message`, a `stacktrace` with the `message` and `frames`, and the cause nested inside it with its own `message` and `frames`.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionFullDetail.call","exception":{"message":"disk full"},"stacktrace":{"exception":"java.io.IOException","message":"disk full","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}],"cause":{"exception":"java.lang.IllegalStateException","message":"device lost","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest","method":"onException_fullDetail_messageCauseNodeAndStackTraces","file":"ExceptionLoggingScenariosTest.java","line":852}]}},"responsetime":0}: disk full
```

**`MapLoggerAdapter`**, the log message is `disk full` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionFullDetail.call",
  "exception": {
    "message": "disk full"
  },
  "stacktrace": {
    "exception": "java.io.IOException",
    "message": "disk full",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ],
    "cause": {
      "exception": "java.lang.IllegalStateException",
      "message": "device lost",
      "frames": [
        {
          "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest",
          "method": "onException_fullDetail_messageCauseNodeAndStackTraces",
          "file": "ExceptionLoggingScenariosTest.java",
          "line": 852
        }
      ]
    }
  },
  "responsetime": 0
}
```

## 39. `onException_exceptionDetail_logsMaskedLoggableClassFields` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(type = PaymentDeclinedException.class, detail = {MESSAGE, EXCEPTION})
void call() {
    throw new PaymentDeclinedException("Payment declined for order 1042", "1042", "4111111111111111", "05", null);
}
```

**Expected:** `exception` with the `message` and the masked card `4111********1111`; no stack trace.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionLoggableClass.call","exception":{"message":"Payment declined for order 1042","orderId":"1042","cardNumber":"4111********1111","declineCode":"05"},"responsetime":0}: Payment declined for order 1042
```

**`MapLoggerAdapter`**, the log message is `Payment declined for order 1042` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionLoggableClass.call",
  "exception": {
    "message": "Payment declined for order 1042",
    "orderId": "1042",
    "cardNumber": "4111********1111",
    "declineCode": "05"
  },
  "responsetime": 0
}
```

## 40. `onException_differentRulesPerType_ioExceptionGetsClassNameOnly` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(type = IOException.class, detail = {CLASS_NAME})
@OnException(type = PaymentException.class, detail = {MESSAGE, STACK_TRACE})
void call() {
    throw new IOException("disk-MSG");
}
```

**Expected:** The `IOException` rule applies: class name only.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionPerType.call","exception":{"class":"java.io.IOException"},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionPerType.call",
  "exception": {
    "class": "java.io.IOException"
  },
  "responsetime": 0
}
```

## 41. `onException_differentRulesPerType_paymentExceptionGetsMessageAndStackTrace` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(type = IOException.class, detail = {CLASS_NAME})
@OnException(type = PaymentException.class, detail = {MESSAGE, STACK_TRACE})
void call() {
    throw new PaymentException("card declined");
}
```

**Expected:** The `PaymentException` rule applies: `exception.message` and a `stacktrace` with the message.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionPerType.call","exception":{"message":"card declined"},"stacktrace":{"exception":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$PaymentException","message":"card declined","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}]},"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionPerType.call",
  "exception": {
    "message": "card declined"
  },
  "stacktrace": {
    "exception": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$PaymentException",
    "message": "card declined",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ]
  },
  "responsetime": 0
}
```

## 42. `onException_overridesAnEmptyLogException_forTheMatchingType` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(type = IllegalStateException.class, detail = {MESSAGE})
void call() {
    throw new IllegalStateException("boom");
}
```

**Expected:** `@OnException` overrides `logException = {}` for `IllegalStateException`: the message `boom` is logged.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionOverEmptyLogException.call","exception":{"message":"boom"},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionOverEmptyLogException.call",
  "exception": {
    "message": "boom"
  },
  "responsetime": 0
}
```

## 43. `onException_nonMatchingTypeFallsBackToAnEmptyLogException_nothingLogged` — ✅

**Setup:**

```java
@LoggableMethod(logException = {})
@OnException(type = IllegalStateException.class, detail = {MESSAGE})
void call() {
    throw new IOException("disk");
}
```

**Expected:** No rule matches `IOException`, so the method's `logException = {}` applies: nothing logged.

**Log output:**

(nothing logged)

## 44. `onException_classNameAndMessage_classNameThenMessage` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = IllegalStateException.class, detail = {CLASS_NAME, MESSAGE})
void call() {
    throw new IllegalStateException("boom");
}
```

**Expected:** `exception` has both the `class` (`java.lang.IllegalStateException`) and the `message` (`boom`), as separate fields.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionClassNameAndMessage.call","exception":{"class":"java.lang.IllegalStateException","message":"boom"},"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionClassNameAndMessage.call",
  "exception": {
    "class": "java.lang.IllegalStateException",
    "message": "boom"
  },
  "responsetime": 0
}
```

## 45. `onException_parentOptsInWithEmptyDetail_onlyTheChildShowsTheException` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = PaymentException.class, detail = {})
void parent() {
    child();
}

@LoggableMethod(logException = {MESSAGE})
void child() {
    throw new PaymentException("card declined");
}
```

**Expected:** The parent opts in (its rule matches) but its detail is empty, so it logs nothing for the exception; only the child shows it (one `exception` node).

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionParentEmptyDetail.call","called":[{"method":"MessageOnly.call","exception":{"message":"card declined"},"responsetime":0}],"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionParentEmptyDetail.call",
  "called": [
    {
      "method": "MessageOnly.call",
      "exception": {
        "message": "card declined"
      },
      "responsetime": 0
    }
  ],
  "responsetime": 0
}
```

## 46. `onException_parentOptsInWithDifferentDetail_eachItemUsesItsOwnDetail` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = PaymentException.class, detail = {CLASS_NAME})
void parent() {
    child();
}

@LoggableMethod(logException = {MESSAGE})
void child() {
    throw new PaymentException("card declined");
}
```

**Expected:** Each item uses its own detail: the parent's `exception` has the class name only, the child's has the message.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionParentClassName.call","called":[{"method":"MessageOnly.call","exception":{"message":"card declined"},"responsetime":0}],"exception":{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$PaymentException"},"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionParentClassName.call",
  "called": [
    {
      "method": "MessageOnly.call",
      "exception": {
        "message": "card declined"
      },
      "responsetime": 0
    }
  ],
  "exception": {
    "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$PaymentException"
  },
  "responsetime": 0
}
```

## 47. `onException_parentRuleForAnotherType_doesNotOptIn_childExceptionStaysOnTheChild` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = IOException.class, detail = {MESSAGE})
void parent() {
    child();
}

@LoggableMethod(logException = {MESSAGE})
void child() {
    throw new PaymentException("card declined");
}
```

**Expected:** The parent's rule is for `IOException`, so it does not opt in: the exception appears only under the child.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionParentOtherType.call","called":[{"method":"MessageOnly.call","exception":{"message":"card declined"},"responsetime":0}],"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionParentOtherType.call",
  "called": [
    {
      "method": "MessageOnly.call",
      "exception": {
        "message": "card declined"
      },
      "responsetime": 0
    }
  ],
  "responsetime": 0
}
```

## 48. `parentPropagatesChildException_loggedOnceAtChild` — ✅

**Setup:**

```java
@LoggableMethod
void parent() {
    child();
}

@LoggableMethod(logException = {MESSAGE})
void child() {
    throw new IllegalStateException("boom");
}
```

**Expected:** One entry; the exception appears once, under the child (`called`). The parent has no `exception` node.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","called":[{"method":"MessageOnly.call","exception":{"message":"boom"},"responsetime":0}],"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "called": [
    {
      "method": "MessageOnly.call",
      "exception": {
        "message": "boom"
      },
      "responsetime": 0
    }
  ],
  "responsetime": 0
}
```

## 49. `parentWithMatchingOnException_exceptionNodeOnBothItemsButMessageOnlyOnce` — ✅

**Setup:**

```java
@LoggableMethod
@OnException(type = PaymentException.class, detail = {MESSAGE})
void parent() {
    child();
}

@LoggableMethod(logException = {MESSAGE})
void child() {
    throw new PaymentException("card declined");
}
```

**Expected:** The exception is recorded on the child and on the parent (two `exception` nodes); the log message holds it once.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"OnExceptionMessageForPayment.call","called":[{"method":"MessageOnly.call","exception":{"message":"card declined"},"responsetime":0}],"exception":{"message":"card declined"},"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "OnExceptionMessageForPayment.call",
  "called": [
    {
      "method": "MessageOnly.call",
      "exception": {
        "message": "card declined"
      },
      "responsetime": 0
    }
  ],
  "exception": {
    "message": "card declined"
  },
  "responsetime": 0
}
```

## 50. `parentWrapsChildException_wrapperLoggedByParentAndChildKeepsOriginal` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE})
void parent() {
    try {
        child();
    } catch (RuntimeException e) {
        throw new RuntimeException("order failed", e);
    }
}

@LoggableMethod(logException = {MESSAGE})
void child() {
    throw new PaymentException("card declined");
}
```

**Expected:** Wrapper is a different instance, so the parent logs it as well as the child (two `exception` nodes).

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageOnly.call","called":[{"method":"MessageOnly.call","exception":{"message":"card declined"},"responsetime":0}],"exception":{"message":"order failed"},"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageOnly.call",
  "called": [
    {
      "method": "MessageOnly.call",
      "exception": {
        "message": "card declined"
      },
      "responsetime": 0
    }
  ],
  "exception": {
    "message": "order failed"
  },
  "responsetime": 0
}
```

## 51. `parentThrowsUnrelatedExceptionWithoutCause_childDetailsStillLogged` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE})
void parent() {
    try {
        child();
    } catch (RuntimeException e) {
        throw new IllegalStateException("order failed");
    }
}

@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
void child() {
    throw new PaymentException("card declined");
}
```

**Expected:** Child exception is still logged under the child (`called`), and the parent logs its own exception. Two `exception` nodes: the child's `card declined` and the parent's `order failed`. The log message is the first one, `card declined`: messages are not joined.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageOnly.call","called":[{"method":"MessageAndCause.call","exception":{"message":"card declined"},"stacktrace":{"exception":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$PaymentException","message":"card declined","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}]},"responsetime":0}],"exception":{"message":"order failed"},"responsetime":0}: card declined
```

**`MapLoggerAdapter`**, the log message is `card declined` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageOnly.call",
  "called": [
    {
      "method": "MessageAndCause.call",
      "exception": {
        "message": "card declined"
      },
      "stacktrace": {
        "exception": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$PaymentException",
        "message": "card declined",
        "frames": [
          {
            "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
            "method": "doLoggableMethod",
            "file": "AspectLoggerDelegate.java",
            "line": 228
          }
        ]
      },
      "responsetime": 0
    }
  ],
  "exception": {
    "message": "order failed"
  },
  "responsetime": 0
}
```

## 52. `childWithEmptyDetailParentThrowsUnrelatedException_onlyParentExceptionLogged` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE})
void parent() {
    try {
        child();
    } catch (RuntimeException e) {
        throw new IllegalStateException("order failed");
    }
}

@LoggableMethod(logException = {})
void child() {
    throw new PaymentException("card-secret");
}
```

**Expected:** Only the parent's new exception is logged; the child exception (`card-secret`) appears nowhere.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageOnly.call","called":[{"method":"NoDetail.call","responsetime":0}],"exception":{"message":"order failed"},"responsetime":0}: order failed
```

**`MapLoggerAdapter`**, the log message is `order failed` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageOnly.call",
  "called": [
    {
      "method": "NoDetail.call",
      "responsetime": 0
    }
  ],
  "exception": {
    "message": "order failed"
  },
  "responsetime": 0
}
```

## 53. `exceptionPropagatesThroughTwoParents_loggedOnce` — ✅

**Setup:**

```java
@LoggableMethod
void grandparent() {
    parent();
}

@LoggableMethod
void parent() {
    child();
}

@LoggableMethod(logException = {MESSAGE})
void child() {
    throw new IllegalStateException("boom");
}
```

**Expected:** Logged once, at the child.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","called":[{"method":"DefaultDetail.call","called":[{"method":"MessageOnly.call","exception":{"message":"boom"},"responsetime":0}],"responsetime":0}],"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "called": [
    {
      "method": "DefaultDetail.call",
      "called": [
        {
          "method": "MessageOnly.call",
          "exception": {
            "message": "boom"
          },
          "responsetime": 0
        }
      ],
      "responsetime": 0
    }
  ],
  "responsetime": 0
}
```

## 54. `childWithEmptyDetailPropagatesThroughPlainParent_nothingLoggedAtAll` — ✅

**Setup:**

```java
@LoggableMethod
void parent() {
    child();
}

@LoggableMethod(logException = {})
void child() {
    throw new IllegalStateException("boom");
}
```

**Expected:** Nothing logged at all. The child logs nothing by choice and the parent skips the same instance.

**Log output:**

(nothing logged)

## 55. `childWithEmptyDetailWrappedByParent_wrapperIsLogged` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE})
void parent() {
    try {
        child();
    } catch (RuntimeException e) {
        throw new RuntimeException("outer failed", e);
    }
}

@LoggableMethod(logException = {})
void child() {
    throw new IllegalStateException("inner-boom");
}
```

**Expected:** The parent logs the wrapper (`exception.message` `outer failed`).

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageOnly.call","called":[{"method":"NoDetail.call","responsetime":0}],"exception":{"message":"outer failed"},"responsetime":0}: outer failed
```

**`MapLoggerAdapter`**, the log message is `outer failed` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageOnly.call",
  "called": [
    {
      "method": "NoDetail.call",
      "responsetime": 0
    }
  ],
  "exception": {
    "message": "outer failed"
  },
  "responsetime": 0
}
```

## 56. `globalRuleDoesNotMakeParentRerecordChildException` — ✅

**Setup:**

```java
// ExceptionDetailStrategy bean (global rules)
ExceptionDetailRules.builder()
    .on(IllegalStateException.class, MESSAGE)
    .build();

@LoggableMethod
void parent() {
    child();
}

@LoggableMethod
void child() {
    throw new IllegalStateException("boom");
}
```

**Expected:** Still logged once: only `@OnException` makes a parent re-record.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","called":[{"method":"DefaultDetail.call","exception":{"message":"boom"},"responsetime":0}],"responsetime":0}: boom
```

**`MapLoggerAdapter`**, the log message is `boom` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "called": [
    {
      "method": "DefaultDetail.call",
      "exception": {
        "message": "boom"
      },
      "responsetime": 0
    }
  ],
  "responsetime": 0
}
```

## 57. `loggableClassException_default_classMessageAndExceptionFieldsLoggedTogether` — ✅

**Setup:**

```java
@LoggableMethod
void call() {
    throw new SecretException("X-42");
}
```

**Expected:** One `exception` object: the `class` (the exception class name), the `message` (`secret failure`) and the structured fields (`code: X-42`).

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"DefaultDetail.call","exception":{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$SecretException","message":"secret failure","code":"X-42"},"stacktrace":{"exception":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$SecretException","message":"secret failure","frames":[{"class":"ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate","method":"doLoggableMethod","file":"AspectLoggerDelegate.java","line":228}]},"responsetime":0}: secret failure
```

**`MapLoggerAdapter`**, the log message is `secret failure` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "DefaultDetail.call",
  "exception": {
    "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$SecretException",
    "message": "secret failure",
    "code": "X-42"
  },
  "stacktrace": {
    "exception": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$SecretException",
    "message": "secret failure",
    "frames": [
      {
        "class": "ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate",
        "method": "doLoggableMethod",
        "file": "AspectLoggerDelegate.java",
        "line": 228
      }
    ]
  },
  "responsetime": 0
}
```

## 58. `loggableClassException_exceptionOnly_fieldsWithoutClassOrMessage` — ✅

**Setup:**

```java
@LoggableMethod(logException = {EXCEPTION})
void call() {
    throw new SecretException("X-42");
}
```

**Expected:** `exception` has only the fields (`code: X-42`): no `class`, no `message` and no stack trace.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"ExceptionFieldsOnly.call","exception":{"code":"X-42"},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "ExceptionFieldsOnly.call",
  "exception": {
    "code": "X-42"
  },
  "responsetime": 0
}
```

## 59. `loggableClassException_messageOnly_messageWithoutFields` — ✅

**Setup:**

```java
@LoggableMethod(logException = {MESSAGE})
void call() {
    throw new SecretException("X-42");
}
```

**Expected:** `exception` has only the `message`; `X-42` appears nowhere.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"MessageOnly.call","exception":{"message":"secret failure"},"responsetime":0}: secret failure
```

**`MapLoggerAdapter`**, the log message is `secret failure` and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "MessageOnly.call",
  "exception": {
    "message": "secret failure"
  },
  "responsetime": 0
}
```

## 60. `loggableClassException_classNameOnly_fieldsAreNotLogged` — ✅

**Setup:**

```java
@LoggableMethod(logException = {CLASS_NAME})
void call() {
    throw new SecretException("X-42");
}
```

**Expected:** `exception` has only the `class`; no message and no fields, and `X-42` appears nowhere.

**Log output:**

**`DefaultLoggerAdapter`**, the logged line:

```json
{"ts":"2018-06-14T18:13:20Z","method":"ClassNameOnly.call","exception":{"class":"ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$SecretException"},"responsetime":0}: 
```

**`MapLoggerAdapter`**, the log message is empty and the structured fields are:

```json
{
  "logId": "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41",
  "method": "ClassNameOnly.call",
  "exception": {
    "class": "ie.bitstep.mango.spring.logging.internal.ExceptionLoggingScenariosTest$SecretException"
  },
  "responsetime": 0
}
```

---

Other unit tests for the same functionality (assert on mocks or contexts, no log output): `DiagnosticContextExceptionDedupeTest` (20 tests, all pass), `AspectExceptionDedupeTest` (5 tests, all pass), `ExceptionDetailResolverTest` (13 tests, all pass), `ExceptionDetailStrategyTest` (11 tests, all pass), `DiagnosticContextLoggerExceptionDetailTest` (11 tests, all pass), `DiagnosticContextItemExceptionDetailTest` (26 tests, all pass).
