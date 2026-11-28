package ie.bitstep.mango.logging.annotations;

/**
 * What to include when an exception is logged for a method. Used by {@link OnException#detail()}
 * and {@link LoggableMethod#logException()}.
 * <ul>
 *   <li>{@link #CLASS_NAME} logs the exception class as {@code exception.class}.</li>
 *   <li>{@link #MESSAGE} logs the (sanitised) exception message as {@code exception.message}, and as
 *   {@code stacktrace.message} with {@link #STACK_TRACE}. An exception without its own message logs none.</li>
 *   <li>{@link #EXCEPTION} adds the exception's {@code @LoggableField}s to {@code exception}
 *   (only for exception classes annotated {@code @LoggableClass}).</li>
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
