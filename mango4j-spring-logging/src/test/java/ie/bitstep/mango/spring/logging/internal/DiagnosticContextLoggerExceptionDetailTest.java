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

import static ie.bitstep.mango.logging.annotations.ExceptionDetail.CAUSE;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.CLASS_NAME;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.EXCEPTION;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.MESSAGE;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.STACK_TRACE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * How {@link DiagnosticContextLogger} turns the resolved exception detail into the logged message and level.
 */
@ExtendWith(MockitoExtension.class)
class DiagnosticContextLoggerExceptionDetailTest {

	@SuppressWarnings("unused")
	static class Fixture {
		@LoggableMethod
		public void defaults() {
		}

		@LoggableMethod(logException = {})
		public void none() {
		}

		@LoggableMethod(logException = {CLASS_NAME})
		public void classOnly() {
		}

		@LoggableMethod(logException = {MESSAGE, CAUSE})
		public void messageAndCause() {
		}

		@LoggableMethod(logException = {MESSAGE})
		public void messageOnly() {
		}

		@LoggableMethod(logException = {MESSAGE, EXCEPTION})
		public void messageInException() {
		}

		@LoggableMethod(logException = {MESSAGE, STACK_TRACE})
		public void messageInStackTrace() {
		}

		@LoggableMethod
		@OnException(type = IllegalStateException.class, detail = {})
		public void onExceptionNone() {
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
		MethodInfo root = mi("defaults");
		rootMethod = Fixture.class.getMethod("defaults").getAnnotation(LoggableMethod.class);
		dc = new DiagnosticContext();
		dc.push(root);
	}

	@AfterEach
	void destroy() {
		DiagnosticContextLogger.setEnabled(true);
		MDCTestUtils.cleanup();
	}

	private static MethodInfo mi(String name) throws NoSuchMethodException {
		return new MethodInfo(Fixture.class, Fixture.class.getMethod(name));
	}

	private void thrown(Throwable t, String method) throws NoSuchMethodException {
		dc.getThrown().add(new ThrowableInfo(t, mi(method)));
	}

	@Test
	void classNameOnly_logMessageIsEmpty() throws Exception {
		IllegalStateException ex = new IllegalStateException("secret");
		thrown(ex, "classOnly");
		given(levelStrategy.getLogLevel(eq(ex), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq(""));
	}

	@Test
	void messageAndCause_causeIsNotPartOfTheMessage() throws Exception {
		RuntimeException ex = new RuntimeException("outer", new IllegalArgumentException("inner"));
		thrown(ex, "messageAndCause");
		given(levelStrategy.getLogLevel(eq(ex), any())).willReturn(Level.ERROR);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.ERROR), any(), eq("outer"));
	}

	@Test
	void mixedDetail_droppedExceptionIsIgnoredForMessageAndLevel() throws Exception {
		IllegalStateException dropped = new IllegalStateException("dropped");
		RuntimeException logged = new RuntimeException("kept");
		thrown(dropped, "none");
		thrown(logged, "messageOnly");
		given(levelStrategy.getLogLevel(eq(logged), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq("kept"));
		verify(levelStrategy, never()).getLogLevel(eq(dropped), any());
	}

	@Test
	void mixedDetail_firstMessageWins_notJoined() throws Exception {
		RuntimeException first = new RuntimeException("first");
		IllegalStateException dropped = new IllegalStateException("dropped");
		IllegalArgumentException second = new IllegalArgumentException("second");
		thrown(first, "messageOnly");
		thrown(dropped, "none");
		thrown(second, "classOnly");
		given(levelStrategy.getLogLevel(any(), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq("first"));
	}

	@Test
	void sameExceptionRecordedTwice_oneEntry() throws Exception {
		RuntimeException ex = new RuntimeException("kept");
		thrown(ex, "messageOnly");
		thrown(ex, "messageOnly");    // e.g. a parent that opted in with @OnException
		given(levelStrategy.getLogLevel(eq(ex), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq("kept"));
	}

	@Test
	void severalExceptions_firstMessageWins() throws Exception {
		RuntimeException first = new RuntimeException("same");
		RuntimeException second = new RuntimeException("same");
		thrown(first, "messageOnly");
		thrown(second, "messageOnly");
		given(levelStrategy.getLogLevel(any(), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq("same"));
	}

	@Test
	void onExceptionWithEmptyDetail_nothingLogged() throws Exception {
		thrown(new IllegalStateException("x"), "onExceptionNone");

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter, never()).logException(any(), any(), any(), any());
	}

	@Test
	void onExceptionNotMatching_usesLogException() throws Exception {
		RuntimeException ex = new RuntimeException("kept");
		thrown(ex, "onExceptionNone");
		given(levelStrategy.getLogLevel(eq(ex), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq(""));
	}

	@Test
	void messageIsTakenFromTheFirstExceptionThatLogsOne_evenIfAnEarlierOneDoesNot() throws Exception {
		RuntimeException noMessageDetail = new RuntimeException("not-logged");
		IllegalStateException withMessageDetail = new IllegalStateException("logged");
		thrown(noMessageDetail, "classOnly");        // CLASS_NAME only: its message is not logged
		thrown(withMessageDetail, "messageOnly");       // MESSAGE: this one fills the log message
		given(levelStrategy.getLogLevel(any(), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq("logged"));
	}

	@Test
	void messageIsEmptyWhenNoLoggedExceptionHasMessageSelected() throws Exception {
		thrown(new RuntimeException("secret"), "classOnly");
		given(levelStrategy.getLogLevel(any(), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq(""));
	}

	@Test
	void exceptionWithoutAMessageOfItsOwn_doesNotContributeAndTheNextOneDoes() throws Exception {
		RuntimeException wrapper = new RuntimeException(new IllegalStateException("inner-only"));    // message derived from the cause
		RuntimeException other = new RuntimeException("other");
		thrown(wrapper, "messageOnly");
		thrown(other, "messageOnly");
		given(levelStrategy.getLogLevel(any(), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq("other"));
	}

	@Test
	void messageInTheExceptionObject_isNotRepeatedInTheLogMessage() throws Exception {
		thrown(new RuntimeException("kept"), "messageInException");
		given(levelStrategy.getLogLevel(any(), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq(""));
	}

	@Test
	void messageInTheStackTrace_isNotRepeatedInTheLogMessage() throws Exception {
		thrown(new RuntimeException("kept"), "messageInStackTrace");
		given(levelStrategy.getLogLevel(any(), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq(""));
	}

	@Test
	void defaultDetail_messageIsInTheContainers_logMessageIsEmpty() throws Exception {
		thrown(new RuntimeException("kept"), "defaults");
		given(levelStrategy.getLogLevel(any(), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq(""));
	}

	@Test
	void wrapperWithTheMessageInAContainer_doesNotHideTheMessageOfAnExceptionWithNoContainer() throws Exception {
		thrown(new RuntimeException("in-container"), "messageInException");
		thrown(new IllegalStateException("needs-the-log"), "messageOnly");
		given(levelStrategy.getLogLevel(any(), any())).willReturn(Level.WARN);

		diagnosticContextLogger.logExitOrException(rootMethod, dc);

		verify(loggerAdapter).logException(any(), eq(Level.WARN), any(), eq("needs-the-log"));
	}
}
