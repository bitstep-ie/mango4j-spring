# mango4j-spring - Change log

## 1.0.0

 * Java 25, Spring Boot 4.1; built against mango4j 1.0.0
 * Moved into the `mango4j` repository and released with the core modules at one version
 * Exception logging is configurable: `@LoggableMethod.logException` is now an array of `ExceptionDetail`
   (`CLASS_NAME`, `MESSAGE`, `CAUSE`, `EXCEPTION`, `STACK_TRACE`), with the new `@OnException` per
   exception type and a global `ExceptionDetailStrategy` bean. See [exception logging](../logging/exception-logging.md)
 * An exception is logged once, at the method that threw it; a parent that only propagates it does not log it again
   unless it has a matching `@OnException`
 * **Breaking:** `logException = true|false` is replaced by the array (`false` is `{}`); `stacktrace` is now an object
   (`exception`, `message`, `frames`, `cause`) instead of a list of lines; the flat `method` (`OrderService.place`, no package) is replaced by a `source` node
   (`class` with the package, `method` and `line`), on every entry and nested call; there is no `reason` field: the
   class, the message and the fields of a `@LoggableClass` exception are in one `exception` object (`class`, `message`,
   then the fields), and the log message is the message of the first exception that selects `MESSAGE` but neither `EXCEPTION` nor
   `STACK_TRACE` (empty otherwise) instead of the texts joined with `; `; exceptions are
   recorded on the method that threw them, not on the root method
