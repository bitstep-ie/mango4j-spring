package ie.bitstep.mango.spring.logging.aspect;

import ie.bitstep.mango.spring.logging.internal.AspectLoggerDelegate;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import static ie.bitstep.mango.spring.logging.aspect.AspectLogger.ORDER;

/**
 * Aspect for Diagnostic Context logging.
 */
@Aspect
@Order(ORDER)
@Component
@RequiredArgsConstructor
public class AspectLogger {
	private final AspectLoggerDelegate delegate;
	/**
	 * The aspect runs outside every other aspect (lowest number, highest precedence), so one log entry covers the
	 * whole call. Use it as the reference to order your own aspects: {@code ORDER + 1} runs just inside this one.
	 */
	public static final int ORDER = Ordered.HIGHEST_PRECEDENCE;

	@Around("execution(@ie.bitstep.mango.logging.annotations.LoggableMethod * *(..))")
	public Object interceptLoggableMethod(ProceedingJoinPoint joinPoint) throws Throwable {        // NOSONAR
		return delegate.interceptLoggableMethod(joinPoint);
	}

	@Around("execution(@org.springframework.web.bind.annotation.ExceptionHandler * *(..))")
	public Object interceptExceptionHandler(ProceedingJoinPoint joinPoint) throws Throwable {    // NOSONAR
		return delegate.interceptExceptionHandler(joinPoint);
	}

}
