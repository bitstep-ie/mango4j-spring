package ie.bitstep.mango.logging.annotations;

/**
 * What to include when an exception is logged for a method. Used by {@link OnException#detail()}
 * and {@link LoggableMethod#logException()}.
 * <ul>
 *   <li>{@link #CLASS_NAME} logs the exception class as {@code exception.class}. It creates the {@code exception}
 *   object by itself; {@link #EXCEPTION} is not needed for the class.</li>
 *   <li>{@link #MESSAGE} logs the (sanitised) exception message: as {@code exception.message} with
 *   {@link #EXCEPTION}, as {@code stacktrace.message} with {@link #STACK_TRACE}, and as the log message when neither
 *   is selected. An exception without a message of its own logs none.</li>
 *   <li>{@link #EXCEPTION} logs the {@code exception} object: with {@link #MESSAGE} it holds the message, and for
 *   exception classes annotated {@code @LoggableClass} it also holds the {@code @LoggableField}s.</li>
 *   <li>{@link #STACK_TRACE} logs the stack trace as {@code stacktrace}; {@link #CAUSE} nests the cause chain in it.</li>
 * </ul>
 */
public enum ExceptionDetail {
	CLASS_NAME,
	MESSAGE,
	CAUSE,
	EXCEPTION,
	STACK_TRACE
}
