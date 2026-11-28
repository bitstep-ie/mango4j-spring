package ie.bitstep.mango.spring.logging.internal;

import ie.bitstep.mango.logging.adapter.LoggerAdapter;
import ie.bitstep.mango.logging.annotations.LoggableMethod;
import ie.bitstep.mango.logging.annotations.OnException;
import ie.bitstep.mango.logging.test.MDCTestUtils;
import ie.bitstep.mango.spring.aop.MethodInfo;
import ie.bitstep.mango.spring.aop.ThrowableInfo;
import ie.bitstep.mango.spring.logging.dc.DiagnosticContext;
import ie.bitstep.mango.spring.logging.level.ExceptionLogLevelStrategy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.event.Level;

import java.io.IOException;

import static ie.bitstep.mango.logging.annotations.ExceptionDetail.CAUSE;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.CLASS_NAME;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.EXCEPTION;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.MESSAGE;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.STACK_TRACE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * A rule for an exception type applies to every subclass of it, unless a subclass has a rule of its own: the rule
 * with the most specific matching type wins. Checked with {@code detail = {}}, which logs nothing, as well as with a
 * non-empty detail, and through the logger as well as the resolver.
 */
@ExtendWith(MockitoExtension.class)
class OnExceptionHierarchyTest {

	static class ValidationException extends RuntimeException {
		ValidationException(String message) {
			super(message);
		}
	}

	/** a subclass with a rule of its own on the method below */
	static class FieldValidationException extends ValidationException {
		FieldValidationException(String message) {
			super(message);
		}
	}

	/** a subclass of the subclass that has a rule: it uses that subclass's rule, not the base rule */
	static class RequiredFieldException extends FieldValidationException {
		RequiredFieldException(String message) {
			super(message);
		}
	}

	/** a subclass with no rule anywhere: it uses the base rule */
	static class SchemaValidationException extends ValidationException {
		SchemaValidationException(String message) {
			super(message);
		}
	}

	@SuppressWarnings("unused")
	static class Fixture {
		@LoggableMethod
		@OnException(type = ValidationException.class, detail = {})
		@OnException(type = FieldValidationException.class, detail = {CLASS_NAME})
		public void validate() {
		}

		/** the only rule is the base one, with {} */
		@LoggableMethod
		@OnException(type = ValidationException.class, detail = {})
		public void baseOnly() {
		}

		/** the subclass rule is declared first: the order must not matter */
		@LoggableMethod
		@OnException(type = FieldValidationException.class, detail = {CLASS_NAME})
		@OnException(type = ValidationException.class, detail = {})
		public void subclassDeclaredFirst() {
		}

		@LoggableMethod
		public void root() {
		}
	}

	@InjectMocks
	private DiagnosticContextLogger diagnosticContextLogger;

	@Mock
	private LoggerAdapter loggerAdapter;

	@Mock
	private ExceptionLogLevelStrategy levelStrategy;

	private DiagnosticContext dc;
	private LoggableMethod rootMethod;

	@BeforeEach
	void setup() throws Exception {
		MDCTestUtils.init();
		DiagnosticContextLogger.setEnabled(true);
		rootMethod = Fixture.class.getMethod("root").getAnnotation(LoggableMethod.class);
		dc = new DiagnosticContext();
		dc.push(mi("root"));
	}

	@AfterEach
	void destroy() {
		DiagnosticContextLogger.setEnabled(true);
		MDCTestUtils.cleanup();
	}

	private static MethodInfo mi(String name) throws NoSuchMethodException {
		return new MethodInfo(Fixture.class, Fixture.class.getMethod(name));
	}

	// ---- the resolver ----------------------------------------------------------------------------

	@Test
	void ruleOnTheBaseType_withEmptyDetail_matchesTheTypeItselfAndEverySubclass() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("baseOnly"), new ValidationException("x"))).isEmpty();
		assertThat(ExceptionDetailResolver.resolve(mi("baseOnly"), new FieldValidationException("x"))).isEmpty();
		assertThat(ExceptionDetailResolver.resolve(mi("baseOnly"), new RequiredFieldException("x"))).isEmpty();
		assertThat(ExceptionDetailResolver.resolve(mi("baseOnly"), new SchemaValidationException("x"))).isEmpty();
	}

	@Test
	void subclassWithItsOwnRule_usesItsOwnRule_notTheBaseRule() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("validate"), new FieldValidationException("x")))
			.containsExactly(CLASS_NAME);
	}

	@Test
	void subclassOfASubclassWithARule_usesTheNearestRule() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("validate"), new RequiredFieldException("x")))
			.containsExactly(CLASS_NAME);
	}

	@Test
	void subclassWithNoRuleOfItsOwn_usesTheBaseRule() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("validate"), new SchemaValidationException("x"))).isEmpty();
		assertThat(ExceptionDetailResolver.resolve(mi("validate"), new ValidationException("x"))).isEmpty();
	}

	@Test
	void theOrderTheRulesAreDeclaredIn_doesNotMatter() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("subclassDeclaredFirst"), new FieldValidationException("x")))
			.containsExactly(CLASS_NAME);
		assertThat(ExceptionDetailResolver.resolve(mi("subclassDeclaredFirst"), new SchemaValidationException("x"))).isEmpty();
	}

	@Test
	void anUnrelatedException_fallsBackToTheMethodsLogException() throws Exception {
		assertThat(ExceptionDetailResolver.resolve(mi("validate"), new IOException("x")))
			.containsExactlyInAnyOrder(CLASS_NAME, MESSAGE, CAUSE, EXCEPTION, STACK_TRACE);    // the default of @LoggableMethod
	}

	// ---- through the logger: what is actually written --------------------------------------------

	private void thrown(Throwable t, String method) throws NoSuchMethodException {
		dc.getThrown().add(new ThrowableInfo(t, mi(method)));
	}

	@Test
	void emptyDetailOnTheBaseRule_logsNothingForTheTypeAndAllSubclassesWithoutARule() throws Exception {
		thrown(new ValidationException("a"), "validate");
		thrown(new SchemaValidationException("b"), "validate");

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter, never()).logException(any(), any(), any(), any());
	}

	@Test
	void subclassWithItsOwnRule_isLoggedAccordingToThatRule() throws Exception {
		FieldValidationException ex = new FieldValidationException("secret");
		thrown(ex, "validate");
		given(levelStrategy.getLogLevel(eq(ex), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq(""));    // CLASS_NAME only: no message anywhere
	}

	@Test
	void subclassWithARule_andASiblingWithout_onlyTheOneWithTheRuleIsLogged() throws Exception {
		FieldValidationException logged = new FieldValidationException("logged");
		SchemaValidationException silent = new SchemaValidationException("silent");
		thrown(silent, "validate");
		thrown(logged, "validate");
		given(levelStrategy.getLogLevel(eq(logged), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(levelStrategy, never()).getLogLevel(eq(silent), any());    // not part of the entry at all
		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq(""));
	}
}
