package ie.bitstep.mango.spring.logging.internal;

import ie.bitstep.mango.logging.annotations.LoggableMethod;
import ie.bitstep.mango.logging.annotations.OnException;
import ie.bitstep.mango.spring.aop.MethodInfo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

import static ie.bitstep.mango.logging.annotations.ExceptionDetail.CAUSE;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.CLASS_NAME;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.EXCEPTION;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.MESSAGE;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.STACK_TRACE;
import static org.assertj.core.api.Assertions.assertThat;

class ExceptionDetailResolverTest {

	@SuppressWarnings("unused")
	static class Fixture {
		public void notAnnotated() {
		}

		@LoggableMethod
		public void defaults() {
		}

		@LoggableMethod(logException = {})
		public void none() {
		}

		@LoggableMethod(logException = {CLASS_NAME})
		public void classOnly() {
		}

		@LoggableMethod(logException = {MESSAGE})
		@OnException(type = IOException.class, detail = {CLASS_NAME})
		@OnException(type = IllegalStateException.class, detail = {})
		public void rules() {
		}

		@LoggableMethod
		@OnException(type = RuntimeException.class, detail = {CLASS_NAME})
		@OnException(type = IllegalStateException.class, detail = {MESSAGE})
		public void broadRuleDeclaredFirst() {
		}

		@LoggableMethod
		@OnException(type = IllegalStateException.class, detail = {MESSAGE})
		@OnException(type = RuntimeException.class, detail = {CLASS_NAME})
		public void specificRuleDeclaredFirst() {
		}

		@LoggableMethod
		@OnException(type = {Exception.class, IllegalStateException.class}, detail = {CAUSE})
		@OnException(type = RuntimeException.class, detail = {STACK_TRACE})
		public void typeArrayMixedWithSingleRule() {
		}
	}

	private static MethodInfo mi(String name) throws NoSuchMethodException {
		return new MethodInfo(Fixture.class, Fixture.class.getMethod(name));
	}

	private final RuntimeException ex = new RuntimeException("outer", new IllegalArgumentException("inner"));

	@Test
	void resolve_notAnnotatedOrNullMethodInfo_usesDefault() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("notAnnotated"), ex)).containsExactlyInAnyOrder(CLASS_NAME, MESSAGE, CAUSE, EXCEPTION, STACK_TRACE);
		assertThat(ExceptionDetailResolver.resolve(null, ex)).containsExactlyInAnyOrder(CLASS_NAME, MESSAGE, CAUSE, EXCEPTION, STACK_TRACE);
	}

	@Test
	void resolve_loggableMethodDefault() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("defaults"), ex)).containsExactlyInAnyOrder(CLASS_NAME, MESSAGE, CAUSE, EXCEPTION, STACK_TRACE);
	}

	@Test
	void resolve_emptyLogException_isEmpty() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("none"), ex)).isEmpty();
	}

	@Test
	void resolve_logExceptionArray() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("classOnly"), ex)).containsExactlyInAnyOrder(CLASS_NAME);
	}

	@Test
	void resolve_onExceptionRuleWinsOverLogException() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("rules"), new IOException("x"))).containsExactly(CLASS_NAME);
		assertThat(ExceptionDetailResolver.resolve(mi("rules"), new IllegalStateException("x"))).isEmpty();
	}

	@Test
	void resolve_onException_mostSpecificTypeWins_whateverOrderTheyAreDeclaredIn() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("broadRuleDeclaredFirst"), new IllegalStateException())).containsExactly(MESSAGE);
		assertThat(ExceptionDetailResolver.resolve(mi("specificRuleDeclaredFirst"), new IllegalStateException())).containsExactly(MESSAGE);
		// a type the specific rule does not cover falls to the broad one, again in either order
		assertThat(ExceptionDetailResolver.resolve(mi("broadRuleDeclaredFirst"), new IllegalArgumentException())).containsExactly(CLASS_NAME);
		assertThat(ExceptionDetailResolver.resolve(mi("specificRuleDeclaredFirst"), new IllegalArgumentException())).containsExactly(CLASS_NAME);
	}

	@Test
	void resolve_onException_typeArrayEntriesAreRankedIndividually() throws Exception {
		// IllegalStateException is listed (exact) in the first rule, RuntimeException (nearest superclass) in the second
		assertThat(ExceptionDetailResolver.resolve(mi("typeArrayMixedWithSingleRule"), new IllegalStateException())).containsExactly(CAUSE);
		assertThat(ExceptionDetailResolver.resolve(mi("typeArrayMixedWithSingleRule"), new IllegalArgumentException())).containsExactly(STACK_TRACE);
		assertThat(ExceptionDetailResolver.resolve(mi("typeArrayMixedWithSingleRule"), new IOException())).containsExactly(CAUSE);
	}

	@Test
	void resolve_noMatchingRule_fallsBackToLogException() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("rules"), ex)).containsExactly(MESSAGE);
	}

	@Test
	void message_isTheExceptionsOwnMessage() {
		assertThat(ExceptionDetailResolver.message(ex)).isEqualTo("outer");
	}

	@Test
	void message_causesAreNotPartOfTheText() {
		RuntimeException chain = new RuntimeException("outer",
			new IllegalStateException("middle", new IllegalArgumentException("inner")));

		assertThat(ExceptionDetailResolver.message(chain)).isEqualTo("outer");
	}

	@Test
	void message_wrapperWhoseMessageIsOnlyTheCause_hasNone() {
		RuntimeException wrapper = new RuntimeException(new IllegalStateException("inner-MSG"));
		assertThat(wrapper.getMessage()).contains("inner-MSG");    // the JDK derives it from the cause

		assertThat(ExceptionDetailResolver.message(wrapper)).isNull();
	}

	@Test
	void message_noMessage_isNull() {
		assertThat(ExceptionDetailResolver.message(new RuntimeException())).isNull();
		assertThat(ExceptionDetailResolver.message(new RuntimeException(""))).isNull();
	}

	@Test
	void item_toLoggable_honoursDetail() throws Exception {
		assertThat(loggableFor("none", ex)).doesNotContainKeys("stacktrace", "exception");
		assertThat(loggableFor("classOnly", ex)).containsEntry("exception", Map.of("class", "java.lang.RuntimeException"))
			.doesNotContainKey("stacktrace");
		assertThat(loggableFor("defaults", ex)).containsKeys("exception", "stacktrace");
	}

	private Map<String, Object> loggableFor(String method, Throwable t) throws Exception {
		DiagnosticContextItem item = new DiagnosticContextItem(mi(method), null);
		item.putThrowable(t);
		return item.toLoggable();
	}
}
