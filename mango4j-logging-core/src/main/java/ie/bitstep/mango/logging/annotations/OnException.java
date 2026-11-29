package ie.bitstep.mango.logging.annotations;

import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Declares how a method logs the given exception types. Presence of a matching {@code @OnException}
 * also opts the method in to recording an exception that was simply propagated from the last
 * method it called (which is otherwise skipped to avoid duplicate logging).
 * <p>
 * The rule with the most specific matching type wins (the exact class, else the nearest superclass), so the order the
 * rules are declared in does not matter.
 */
@Retention(RUNTIME)
@Target({METHOD})
@Repeatable(OnExceptions.class)
public @interface OnException {

	/**
	 * The exception types this rule applies to: one or several, as in {@code type = IOException.class} or
	 * {@code type = {IOException.class, TimeoutException.class}}. The subclasses of each type match too, unless a
	 * more specific rule matches them. Defaults to {@link Throwable}, which matches every exception that no more
	 * specific rule matches.
	 */
	Class<? extends Throwable>[] type() default {Throwable.class};

	/**
	 * What to log for the matching exceptions. An empty array logs nothing about them.
	 */
	ExceptionDetail[] detail();
}
