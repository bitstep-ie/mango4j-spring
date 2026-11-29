package ie.bitstep.mango.spring.logging.internal;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import ie.bitstep.mango.logging.adapter.DefaultLoggerAdapter;
import net.logstash.logback.encoder.LogstashEncoder;
import net.logstash.logback.fieldnames.LogstashFieldNames;
import ie.bitstep.mango.logging.adapter.LoggerAdapter;
import ie.bitstep.mango.logging.annotations.LoggableClass;
import ie.bitstep.mango.logging.annotations.LoggableField;
import ie.bitstep.mango.logging.annotations.LoggableMethod;
import ie.bitstep.mango.logging.annotations.OnException;
import ie.bitstep.mango.logging.internal.LoggerMapper;
import ie.bitstep.mango.logging.test.MDCTestUtils;
import ie.bitstep.mango.spring.logging.adapter.MapLoggerAdapter;
import ie.bitstep.mango.spring.logging.dc.DiagnosticContext;
import ie.bitstep.mango.spring.logging.test.data.AccountLockedException;
import ie.bitstep.mango.spring.logging.test.data.PaymentDeclinedException;
import ie.bitstep.mango.spring.logging.dc.DiagnosticContextThreadLocal;
import ie.bitstep.mango.spring.logging.detail.ExceptionDetailRules;
import ie.bitstep.mango.spring.logging.level.DefaultExceptionLogLevelStrategy;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.mockito.Mockito;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import static ie.bitstep.mango.logging.annotations.ExceptionDetail.CAUSE;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.CLASS_NAME;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.EXCEPTION;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.MESSAGE;
import static ie.bitstep.mango.logging.annotations.ExceptionDetail.STACK_TRACE;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * End to end exception logging scenarios: the real aspect delegate, the real {@link DiagnosticContextLogger}
 * and the real level strategy, with an adapter that captures what would be logged.
 * Each scenario's captured output is written to {@code target/scenario-output/<test>.txt} for the test report.
 */
class ExceptionLoggingScenariosTest {

	// ---- fixtures ------------------------------------------------------------------------------

	static class PaymentException extends RuntimeException {
		PaymentException(String m) {
			super(m);
		}
	}

	@LoggableClass
	static class SecretException extends RuntimeException {
		@LoggableField(name = "code")
		private final String code;

		SecretException(String code) {
			super("secret failure");
			this.code = code;
		}
	}

	/** a base type for the rule hierarchy scenarios */
	static class ValidationException extends RuntimeException {
		ValidationException(String message) {
			super(message);
		}
	}

	/** has a rule of its own in {@link OnExceptionValidationHierarchy} */
	static class FieldValidationException extends ValidationException {
		FieldValidationException(String message) {
			super(message);
		}
	}

	/** extends the class that has a rule, and has none itself */
	static class RequiredFieldException extends FieldValidationException {
		RequiredFieldException(String message) {
			super(message);
		}
	}

	/** has no rule of its own, and is not below the class that has one */
	static class SchemaValidationException extends ValidationException {
		SchemaValidationException(String message) {
			super(message);
		}
	}

	public static class DefaultDetail {
		@LoggableMethod
		public void call() {
		}
	}

	public static class NoDetail {
		@LoggableMethod(logException = {})
		public void call() {
		}
	}

	public static class ClassNameOnly {
		@LoggableMethod(logException = {CLASS_NAME})
		public void call() {
		}
	}

	public static class MessageAndCause {
		@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
		public void call() {
		}
	}

	public static class StackTraceOnly {
		@LoggableMethod(logException = {STACK_TRACE})
		public void call() {
		}
	}

	public static class MessageAndStackTrace {
		@LoggableMethod(logException = {MESSAGE, STACK_TRACE})
		public void call() {
		}
	}

	public static class ReasonCauseStackTrace {
		@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
		public void call() {
		}
	}

	public static class ReasonAndCause {
		@LoggableMethod(logException = {MESSAGE, CAUSE})
		public void call() {
		}
	}

	public static class ReasonExceptionCause {
		@LoggableMethod(logException = {MESSAGE, EXCEPTION, CAUSE})
		public void call() {
		}
	}

	public static class MessageCauseAndStackTrace {
		@LoggableMethod(logException = {MESSAGE, CAUSE, STACK_TRACE})
		public void call() {
		}
	}

	public static class CauseAndStackTrace {
		@LoggableMethod(logException = {CAUSE, STACK_TRACE})
		public void call() {
		}
	}

	public static class ClassNameAndStackTrace {
		@LoggableMethod(logException = {CLASS_NAME, STACK_TRACE})
		public void call() {
		}
	}

	public static class MessageOnly {
		@LoggableMethod(logException = {MESSAGE})
		public void call() {
		}
	}

	public static class MessageInException {
		@LoggableMethod(logException = {MESSAGE, EXCEPTION})
		public void call() {
		}
	}

	public static class ExceptionFieldsOnly {
		@LoggableMethod(logException = {EXCEPTION})
		public void call() {
		}
	}

	public static class OnExceptionNone {
		@LoggableMethod
		@OnException(type = IllegalStateException.class, detail = {})
		public void call() {
		}
	}

	public static class OnExceptionTypeArray {
		@LoggableMethod
		@OnException(type = {IOException.class, IllegalStateException.class}, detail = {CLASS_NAME})
		public void call() {
		}
	}

	public static class OnExceptionCatchAll {
		@LoggableMethod(logException = {})
		@OnException(detail = {MESSAGE})
		public void call() {
		}
	}

	public static class OnExceptionBroadRuleFirst {
		@LoggableMethod
		@OnException(type = RuntimeException.class, detail = {CLASS_NAME})
		@OnException(type = IllegalStateException.class, detail = {MESSAGE})
		public void call() {
		}
	}

	public static class OnExceptionNearestSuperclass {
		@LoggableMethod(logException = {})
		@OnException(type = Exception.class, detail = {MESSAGE, STACK_TRACE})
		@OnException(type = Throwable.class, detail = {CLASS_NAME})
		@OnException(type = RuntimeException.class, detail = {MESSAGE})
		public void call() {
		}
	}

	public static class OnExceptionExactClass {
		@LoggableMethod(logException = {})
		@OnException(type = RuntimeException.class, detail = {CLASS_NAME})
		@OnException(type = PaymentException.class, detail = {MESSAGE})
		public void call() {
		}
	}

	public static class OnExceptionSpecificRuleFirst {
		@LoggableMethod
		@OnException(type = IllegalStateException.class, detail = {MESSAGE})
		@OnException(type = RuntimeException.class, detail = {CLASS_NAME})
		public void call() {
		}
	}

	public static class OnExceptionSuperclassRule {
		@LoggableMethod(logException = {})
		@OnException(type = RuntimeException.class, detail = {MESSAGE})
		public void call() {
		}
	}

	public static class OnExceptionFullDetail {
		@LoggableMethod(logException = {})
		@OnException(type = IOException.class, detail = {MESSAGE, CAUSE, STACK_TRACE})
		public void call() {
		}
	}

	public static class OnExceptionLoggableClass {
		@LoggableMethod(logException = {})
		@OnException(type = PaymentDeclinedException.class, detail = {MESSAGE, EXCEPTION})
		public void call() {
		}
	}

	public static class OnExceptionPerType {
		@LoggableMethod(logException = {})
		@OnException(type = IOException.class, detail = {CLASS_NAME})
		@OnException(type = PaymentException.class, detail = {MESSAGE, STACK_TRACE})
		public void call() {
		}
	}

	public static class OnExceptionOverEmptyLogException {
		@LoggableMethod(logException = {})
		@OnException(type = IllegalStateException.class, detail = {MESSAGE})
		public void call() {
		}
	}

	public static class OnExceptionClassNameAndMessage {
		@LoggableMethod
		@OnException(type = IllegalStateException.class, detail = {CLASS_NAME, MESSAGE})
		public void call() {
		}
	}

	public static class OnExceptionParentEmptyDetail {
		@LoggableMethod
		@OnException(type = PaymentException.class, detail = {})
		public void call() {
		}
	}

	public static class OnExceptionParentClassName {
		@LoggableMethod
		@OnException(type = PaymentException.class, detail = {CLASS_NAME})
		public void call() {
		}
	}

	public static class OnExceptionParentOtherType {
		@LoggableMethod
		@OnException(type = IOException.class, detail = {MESSAGE})
		public void call() {
		}
	}

	public static class OnExceptionClassNameForIo {
		@LoggableMethod(logException = {MESSAGE})
		@OnException(type = IOException.class, detail = {CLASS_NAME})
		public void call() {
		}
	}

	public static class OnExceptionValidationHierarchy {
		@LoggableMethod
		@OnException(type = ValidationException.class, detail = {})
		@OnException(type = FieldValidationException.class, detail = {CLASS_NAME})
		public void call() {
		}
	}

	public static class OnExceptionMessageForPayment {
		@LoggableMethod
		@OnException(type = PaymentException.class, detail = {MESSAGE, EXCEPTION})
		public void call() {
		}
	}

	// ---- harness -------------------------------------------------------------------------------

	private record Hop(Object target, UnaryOperator<Throwable> rethrow) {
		static Hop of(Object target) {
			return new Hop(target, t -> t);
		}

		static Hop wrapping(Object target, UnaryOperator<Throwable> wrap) {
			return new Hop(target, wrap);
		}
	}

	private record Logged(Level level, String message, String json, String defaultAdapterOutput, String mapAdapterOutput) {
	}

	/** a fixed value for the random log id that the MapLoggerAdapter adds from the MDC, so the output is stable */
	private static final String FIXED_LOG_ID = "6f1f6a2e-9a3c-4b8e-8c1a-0d5e2b7c9f41";

	private final DefaultLoggerAdapter defaultAdapter = new DefaultLoggerAdapter();
	private final MapLoggerAdapter mapAdapter = new MapLoggerAdapter();

	/** what the DefaultLoggerAdapter really logs: the formatted message of the event it writes */
	private String defaultAdapterOutput(Consumer<Logger> call) {
		ch.qos.logback.classic.Logger capture =
			(ch.qos.logback.classic.Logger) LoggerFactory.getLogger("scenario.capture." + System.nanoTime());
		ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		capture.addAppender(appender);
		capture.setLevel(ch.qos.logback.classic.Level.TRACE);
		capture.setAdditive(false);
		call.accept(capture);
		return appender.list.isEmpty() ? "" : appender.list.get(0).getFormattedMessage();
	}

	/**
	 * what the MapLoggerAdapter logs, as the Logstash JSON encoder writes the event: the log message becomes the
	 * {@code message} field and the structured arguments become the other fields. The encoder's own timestamp, level,
	 * logger and thread fields are left out so the output is stable, and the random log id is fixed.
	 */
	private String mapAdapterOutput(Consumer<Logger> call) {
		String logId = MDC.get(DiagnosticContext.LOG_KEY_ID);
		MDC.put(DiagnosticContext.LOG_KEY_ID, FIXED_LOG_ID);
		try {
			ch.qos.logback.classic.Logger capture =
				(ch.qos.logback.classic.Logger) LoggerFactory.getLogger("scenario.capture." + System.nanoTime());
			ListAppender<ILoggingEvent> appender = new ListAppender<>();
			appender.start();
			capture.addAppender(appender);
			capture.setLevel(ch.qos.logback.classic.Level.TRACE);
			capture.setAdditive(false);
			call.accept(capture);

			LogstashFieldNames names = new LogstashFieldNames();
			names.setTimestamp(null);
			names.setVersion(null);
			names.setLogger(null);
			names.setThread(null);
			names.setLevel(null);
			names.setLevelValue(null);
			LogstashEncoder encoder = new LogstashEncoder();
			encoder.setContext((ch.qos.logback.classic.LoggerContext) LoggerFactory.getILoggerFactory());
			encoder.setFieldNames(names);
			encoder.setIncludeMdc(false);
			encoder.setIncludeContext(false);
			encoder.start();
			return new String(encoder.encode(appender.list.get(0)), java.nio.charset.StandardCharsets.UTF_8).strip();
		} finally {
			if (logId == null) {
				MDC.remove(DiagnosticContext.LOG_KEY_ID);
			} else {
				MDC.put(DiagnosticContext.LOG_KEY_ID, logId);
			}
		}
	}

	private final List<Logged> logged = new ArrayList<>();
	private String testName;
	private AspectLoggerDelegate delegate;

	@BeforeEach
	void setup(TestInfo info) {
		testName = info.getTestMethod().orElseThrow().getName();
		MDCTestUtils.init();
		DiagnosticContextThreadLocal.unset();
		ReflectionTestUtils.setField(DiagnosticContext.class, "clock", Clock.fixed(Instant.ofEpochMilli(1529000000000L), ZoneId.of("UTC")));

		LoggerAdapter capturing = new LoggerAdapter() {
			public boolean isLogEntryEnabled(Logger logger) {
				return false;
			}

			public void logEntry(Logger logger, Object loggable) {
			}

			public boolean isLogExitEnabled(Logger logger) {
				return true;
			}

			public void logExit(Logger logger, Object loggable) {
				logged.add(new Logged(Level.INFO, "", LoggerMapper.loggableToJsonString(loggable),
					defaultAdapterOutput(l -> defaultAdapter.logExit(l, loggable)),
					mapAdapterOutput(l -> mapAdapter.logExit(l, loggable))));
			}

			public void logException(Logger logger, Level level, Object loggable, String message) {
				logged.add(new Logged(level, message, LoggerMapper.loggableToJsonString(loggable),
					defaultAdapterOutput(l -> defaultAdapter.logException(l, level, loggable, message)),
					mapAdapterOutput(l -> mapAdapter.logException(l, level, loggable, message))));
			}
		};

		delegate = new AspectLoggerDelegate(new DiagnosticContextLogger(capturing, new DefaultExceptionLogLevelStrategy()));
		ReflectionTestUtils.setField(delegate, "clock", Clock.fixed(Instant.ofEpochMilli(1529000000000L), ZoneId.of("UTC")));
	}

	@AfterEach
	void destroy() throws IOException {
		ExceptionDetailResolver.setStrategy(null);
		MDCTestUtils.cleanup();

		StringBuilder out = new StringBuilder();
		if (logged.isEmpty()) {
			out.append("(nothing logged)\n");
		}
		for (Logged l : logged) {
			out.append("LEVEL:   ").append(l.level()).append('\n')
				.append("MESSAGE: ").append(l.message()).append('\n')
				.append("LOG:     ").append(l.json()).append('\n')
				.append("DEFAULT: ").append(l.defaultAdapterOutput()).append('\n')
				.append("MAP:     ").append(l.mapAdapterOutput()).append('\n');
		}
		Path dir = Path.of("target", "scenario-output");
		Files.createDirectories(dir);
		Files.writeString(dir.resolve(testName + ".txt"), out.toString());
	}

	private ProceedingJoinPoint joinPoint(Object target) throws Exception {
		ProceedingJoinPoint jp = Mockito.mock(ProceedingJoinPoint.class);
		MethodSignature sig = Mockito.mock(MethodSignature.class);
		Mockito.when(sig.getMethod()).thenReturn(target.getClass().getMethod("call"));
		Mockito.when(jp.getSignature()).thenReturn(sig);
		Mockito.when(jp.getTarget()).thenReturn(target);
		Mockito.when(jp.getArgs()).thenReturn(new Object[0]);
		return jp;
	}

	/** hops[0] is the outermost method; the innermost throws {@code thrown}; each outer hop may rethrow a wrapper. */
	private void run(Throwable thrown, Hop... hops) throws Throwable {
		ProceedingJoinPoint[] jps = new ProceedingJoinPoint[hops.length];
		for (int i = 0; i < hops.length; i++) {
			jps[i] = joinPoint(hops[i].target());
		}
		for (int i = 0; i < hops.length; i++) {
			final int idx = i;
			if (i == hops.length - 1) {
				Mockito.when(jps[i].proceed()).thenThrow(thrown);
			} else {
				Mockito.when(jps[i].proceed()).thenAnswer(inv -> {
					try {
						return delegate.interceptLoggableMethod(jps[idx + 1]);
					} catch (Throwable t) {
						throw hops[idx].rethrow().apply(t);
					}
				});
			}
		}
		try {
			delegate.interceptLoggableMethod(jps[0]);
		} catch (Throwable expected) {
			// the exception always propagates to the caller
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> exceptionOf(Map<String, Object> node) {
		return (Map<String, Object>) node.get("exception");
	}

	/** the stack trace object of a log entry (where STACK_TRACE puts the message) */
	@SuppressWarnings("unchecked")
	private static Map<String, Object> traceOf(Map<String, Object> node) {
		return (Map<String, Object>) node.get("stacktrace");
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> logMap() {
		return new ObjectMapper().readValue(only(), Map.class);
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> node(Map<String, Object> map, String key) {
		return (Map<String, Object>) map.get(key);
	}

	/** the stack trace object of an item, or a cause object (which is itself a stack trace object) */
	@SuppressWarnings("unchecked")
	private static Map<String, Object> traceObject(Map<String, Object> node) {
		Object trace = node.get("stacktrace");
		return (Map<String, Object>) (trace != null ? trace : node);
	}

	/** the stack trace as classic lines: the exception line (class, then ": message" if any), then "at ..." frames */
	@SuppressWarnings("unchecked")
	private static List<String> trace(Map<String, Object> node) {
		Map<String, Object> trace = traceObject(node);
		List<String> lines = new java.util.ArrayList<>();
		Object message = trace.get("message");
		lines.add(message == null ? (String) trace.get("exception") : trace.get("exception") + ": " + message);
		for (Map<String, Object> frame : (List<Map<String, Object>>) trace.get("frames")) {
			lines.add("at " + frame.get("class") + "." + frame.get("method") + "(" + frame.get("file")
				+ (frame.get("line") != null ? ":" + frame.get("line") : "") + ")");
		}
		return lines;
	}

	/** the cause nested in the stack trace object, or null */
	@SuppressWarnings("unchecked")
	private static Map<String, Object> causeOf(Map<String, Object> node) {
		return (Map<String, Object>) traceObject(node).get("cause");
	}

	private String only() {
		assertThat(logged).hasSize(1);
		return logged.get(0).json();
	}

	// ---- single method: detail from logException -----------------------------------------------

	@Test
	void singleMethod_default_logsMessageCauseAndStackTrace() throws Throwable {
		run(new IllegalStateException("boom", new IllegalArgumentException("inner")), Hop.of(new DefaultDetail()));

		assertThat(logged.get(0).level()).isEqualTo(Level.ERROR);
		assertThat(logged.get(0).message()).isEmpty();    // EXCEPTION and STACK_TRACE carry the message
		Map<String, Object> log = logMap();
		assertThat(exceptionOf(log)).containsEntry("message", "boom");
		assertThat(log).containsKey("stacktrace");
		assertThat(causeOf(log)).containsEntry("message", "inner").containsKey("frames");
	}

	@Test
	void singleMethod_emptyDetail_logsNothing() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new NoDetail()));

		assertThat(logged).isEmpty();
	}

	@Test
	void singleMethod_classNameOnly_noMessageNoStackTrace() throws Throwable {
		run(new IllegalStateException("boom-secret"), Hop.of(new ClassNameOnly()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(only()).contains("\"exception\":{\"class\":\"java.lang.IllegalStateException\"}")
			.doesNotContain("boom-secret").doesNotContain("\"stacktrace\"");
	}

	@Test
	void singleMethod_messageOnly_noCauseNoStackTrace() throws Throwable {
		run(new IllegalStateException("boom", new IllegalArgumentException("inner")), Hop.of(new MessageOnly()));

		assertThat(logged.get(0).message()).isEqualTo("boom");
		assertThat(only()).doesNotContain("\"exception\"").doesNotContain("inner").doesNotContain("\"stacktrace\"");
	}

	@Test
	void singleMethod_stackTraceOnly_stackTraceWithoutExceptionNode() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new StackTraceOnly()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(logMap()).containsKey("stacktrace").doesNotContainKey("exception");    // no class or message
	}

	@Test
	void singleMethod_stackTraceOnly_neverLeaksMessagesFromTheExceptionOrItsCauses() throws Throwable {
		run(new IllegalStateException("outer-LEAKA", new IllegalArgumentException("inner-LEAKB")), Hop.of(new StackTraceOnly()));

		assertThat(only()).contains("\"stacktrace\"")
			.contains("java.lang.IllegalStateException")
			.doesNotContain("Caused by")
			.doesNotContain("LEAK");
	}

	@Test
	void singleMethod_messageAndStackTrace_messageIsInTheStackTraceOnly() throws Throwable {
		run(new IllegalStateException("boom-MSG", new IllegalArgumentException("inner-MSG")), Hop.of(new MessageAndStackTrace()));

		Map<String, Object> log = logMap();
		assertThat(log).doesNotContainKey("reason");
		assertThat(traceObject(log)).containsEntry("exception", "java.lang.IllegalStateException")
			.containsEntry("message", "boom-MSG").doesNotContainKey("cause");
		assertThat(only()).doesNotContain("inner-MSG");
	}

	@Test
	void singleMethod_messageCauseAndStackTrace_causeNodeHasMessageAndOwnTrace() throws Throwable {
		run(new IllegalStateException("boom-MSG", new IllegalArgumentException("inner-MSG")), Hop.of(new MessageCauseAndStackTrace()));

		Map<String, Object> log = logMap();
		assertThat(log).doesNotContainKey("reason");
		assertThat(trace(log).get(0)).isEqualTo("java.lang.IllegalStateException: boom-MSG");
		assertThat(causeOf(log)).containsEntry("exception", "java.lang.IllegalArgumentException").containsEntry("message", "inner-MSG");
		assertThat(trace(causeOf(log)).get(0)).isEqualTo("java.lang.IllegalArgumentException: inner-MSG");
		assertThat(only()).doesNotContain("Caused by");
	}

	@Test
	void singleMethod_causeAndStackTrace_causeNodeHasClassNamesOnly() throws Throwable {
		run(new IllegalStateException("boom-MSG", new IllegalArgumentException("inner-MSG")), Hop.of(new CauseAndStackTrace()));

		Map<String, Object> log = logMap();
		assertThat(trace(log).get(0)).isEqualTo("java.lang.IllegalStateException");
		assertThat(trace(causeOf(log)).get(0)).isEqualTo("java.lang.IllegalArgumentException");
		assertThat(only()).doesNotContain("MSG");
	}

	@Test
	void singleMethod_classNameAndStackTrace_traceHasNoMessages() throws Throwable {
		run(new IllegalStateException("boom-MSG", new IllegalArgumentException("inner-MSG")), Hop.of(new ClassNameAndStackTrace()));

		assertThat(only()).contains("\"exception\":{\"class\":\"java.lang.IllegalStateException\"}")
			.doesNotContain("Caused by")
			.doesNotContain("MSG");
	}

	@Test
	void cause_messageAndCause_causeIsNestedInTheStackTraceWithItsOwnMessage() throws Throwable {
		run(new IllegalStateException("boom", new IllegalArgumentException("inner")), Hop.of(new ReasonCauseStackTrace()));

		assertThat(logged.get(0).message()).isEmpty();    // the message is in the stack trace
		Map<String, Object> log = logMap();
		assertThat(traceOf(log)).containsEntry("message", "boom");
		assertThat(log).doesNotContainKey("cause");
		assertThat(causeOf(log)).containsEntry("message", "inner").containsKey("frames");
	}

	@Test
	void cause_withoutStackTrace_doesNothing() throws Throwable {
		run(new IllegalStateException("boom", new IllegalArgumentException("inner")), Hop.of(new ReasonAndCause()));

		assertThat(logged.get(0).message()).isEqualTo("boom");    // neither EXCEPTION nor STACK_TRACE: the log message
		assertThat(logMap()).doesNotContainKeys("exception", "stacktrace", "cause");
		assertThat(only()).doesNotContain("inner");
	}

	@Test
	void cause_chainOfThreeExceptions_nestedOneInsideTheOther() throws Throwable {
		run(new IllegalStateException("outer", new IllegalArgumentException("middle", new IOException("inner"))),
			Hop.of(new MessageAndCause()));

		Map<String, Object> log = logMap();
		assertThat(log).doesNotContainKey("exception");
		assertThat(traceOf(log)).containsEntry("message", "outer");
		assertThat(causeOf(log)).containsEntry("message", "middle");
		assertThat(causeOf(causeOf(log))).containsEntry("message", "inner");
		assertThat(causeOf(causeOf(causeOf(log)))).isNull();
	}

	@Test
	void cause_causeWithoutMessage_exceptionHasNoMessage() throws Throwable {
		run(new IllegalStateException("boom", new IllegalArgumentException()), Hop.of(new MessageAndCause()));

		assertThat(causeOf(logMap())).containsEntry("exception", "java.lang.IllegalArgumentException").doesNotContainKey("message");
	}

	@Test
	void cause_selectedButExceptionHasNoCause_nothingAppended() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new DefaultDetail()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(only()).contains("\"exception\":{\"class\":\"java.lang.IllegalStateException\",\"message\":\"boom\"}")
			.doesNotContain("Cause:").doesNotContain("Caused by");
	}

	@Test
	void cause_defaultDetail_causeNodeHasItsOwnStackTrace() throws Throwable {
		run(new IllegalStateException("boom", new IllegalArgumentException("inner")), Hop.of(new DefaultDetail()));

		Map<String, Object> log = logMap();
		assertThat(trace(log)).noneMatch(l -> l.startsWith("Caused by"));
		assertThat(trace(causeOf(log)).get(0)).isEqualTo("java.lang.IllegalArgumentException: inner");
	}

	@Test
	void cause_deepChainWithStackTraceOnly_eachCauseIsNestedInItsParentsTrace() throws Throwable {
		run(new IllegalStateException("outer", new IllegalArgumentException("middle", new IOException("inner"))),
			Hop.of(new CauseAndStackTrace()));

		Map<String, Object> log = logMap();
		assertThat(trace(log).get(0)).isEqualTo("java.lang.IllegalStateException");
		assertThat(trace(causeOf(log)).get(0)).isEqualTo("java.lang.IllegalArgumentException");
		assertThat(trace(causeOf(causeOf(log))).get(0)).isEqualTo("java.io.IOException");
		assertThat(only()).doesNotContain("outer").doesNotContain("middle").doesNotContain("inner").doesNotContain("Caused by");
	}

	@Test
	void cause_depthLimit_onlyFiveNestedLevels() throws Throwable {
		Throwable chain = null;
		for (int i = 7; i >= 0; i--) {
			chain = new RuntimeException("level-" + i, chain);
		}

		run(chain, Hop.of(new ReasonCauseStackTrace()));

		Map<String, Object> node = logMap();
		int depth = 0;
		while (causeOf(node) != null) {
			node = causeOf(node);
			depth++;
		}
		assertThat(depth).isEqualTo(5);
		assertThat(node).containsEntry("message", "level-5");
		assertThat(only()).doesNotContain("level-6").doesNotContain("level-7");
	}

	// ---- @LoggableClass exceptions in a cause chain, with masked fields ------------------------------

	private static Throwable declinedBecauseLocked() {
		AccountLockedException locked = new AccountLockedException("Account locked after 5 failed attempts", "ACC-77889900", 5,
			new IOException("Connection reset"));
		return new PaymentDeclinedException("Payment declined for order 1042", "1042", "4111111111111111", "05", locked);
	}

	@Test
	void loggableClassChain_default_exceptionNodeIsOnlyForTheThrownExceptionAndIsMasked() throws Throwable {
		run(declinedBecauseLocked(), Hop.of(new DefaultDetail()));

		Map<String, Object> log = logMap();
		assertThat(exceptionOf(log)).containsEntry("message", "Payment declined for order 1042");
		assertThat(node(log, "exception")).containsEntry("class", PaymentDeclinedException.class.getName())
			.containsEntry("cardNumber", "4111********1111").containsEntry("orderId", "1042").containsEntry("declineCode", "05");
		Map<String, Object> cause = causeOf(log);
		assertThat(cause).containsEntry("message", "Account locked after 5 failed attempts")
			.containsEntry("exception", AccountLockedException.class.getName());    // just the class name: no @LoggableField values
		assertThat(causeOf(cause)).containsEntry("message", "Connection reset").containsEntry("exception", "java.io.IOException");
		assertThat(only()).doesNotContain("4111111111111111").doesNotContain("ACC-77889900").doesNotContain("failedAttempts");
	}

	@Test
	void loggableClassException_exceptionAndCauseWithoutStackTrace_noCauseIsLogged() throws Throwable {
		run(declinedBecauseLocked(), Hop.of(new ReasonExceptionCause()));

		assertThat(only()).doesNotContain("stacktrace").doesNotContain("Account locked").contains("\"cardNumber\":\"4111********1111\"")
			.doesNotContain("4111111111111111").doesNotContain("ACC-77889900");
	}

	@Test
	void singleMethod_messageAndCause_causeIsNestedInTheStackTrace() throws Throwable {
		run(new IllegalStateException("boom", new IllegalArgumentException("inner")), Hop.of(new MessageAndCause()));

		assertThat(logged.get(0).message()).isEmpty();
		Map<String, Object> log = logMap();
		assertThat(traceOf(log)).containsEntry("message", "boom");
		assertThat(log).doesNotContainKey("cause");
		assertThat(causeOf(log)).containsEntry("message", "inner");
		assertThat(trace(causeOf(log)).get(0)).isEqualTo("java.lang.IllegalArgumentException: inner");
	}

	// ---- precedence: @OnException > global rules > logException --------------------------------

	@Test
	void precedence_onExceptionOverridesLogException() throws Throwable {
		run(new IOException("disk-secret"), Hop.of(new OnExceptionClassNameForIo()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(only()).doesNotContain("disk-secret");
	}

	@Test
	void precedence_onExceptionNotMatching_fallsBackToLogException() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new OnExceptionClassNameForIo()));

		assertThat(logged.get(0).message()).isEqualTo("boom");
	}

	@Test
	void precedence_globalRuleOverridesLogException() throws Throwable {
		ExceptionDetailResolver.setStrategy(ExceptionDetailRules.builder().on(IllegalStateException.class, CLASS_NAME).build());

		run(new IllegalStateException("boom-secret"), Hop.of(new DefaultDetail()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(only()).doesNotContain("boom-secret").doesNotContain("\"stacktrace\"");
	}

	@Test
	void precedence_globalRuleWithNoDetail_logsNothing() throws Throwable {
		ExceptionDetailResolver.setStrategy(ExceptionDetailRules.builder().on(IllegalStateException.class).build());

		run(new IllegalStateException("boom"), Hop.of(new DefaultDetail()));

		assertThat(logged).isEmpty();
	}

	@Test
	void precedence_globalRuleNotMatching_fallsBackToLogException() throws Throwable {
		ExceptionDetailResolver.setStrategy(ExceptionDetailRules.builder().on(IOException.class, CLASS_NAME).build());

		run(new IllegalStateException("boom"), Hop.of(new MessageOnly()));

		assertThat(logged.get(0).message()).isEqualTo("boom");
	}

	@Test
	void precedence_onExceptionOverridesGlobalRule() throws Throwable {
		ExceptionDetailResolver.setStrategy(ExceptionDetailRules.builder().on(IOException.class).build());

		run(new IOException("disk"), Hop.of(new OnExceptionClassNameForIo()));

		assertThat(logged.get(0).message()).isEmpty();
	}

	// ---- @OnException settings ---------------------------------------------------------------------

	@Test
	void onException_emptyDetail_logsNothingForTheMatchingType() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new OnExceptionNone()));

		assertThat(logged).isEmpty();
	}

	@Test
	void onException_typeArray_ruleAppliesToEveryListedType() throws Throwable {
		run(new IllegalStateException("boom-MSG"), Hop.of(new OnExceptionTypeArray()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(only()).doesNotContain("boom-MSG").doesNotContain("stacktrace");
	}

	@Test
	void onException_defaultType_matchesAnyException() throws Throwable {
		run(new IOException("disk full"), Hop.of(new OnExceptionCatchAll()));

		assertThat(logged.get(0).message()).isEqualTo("disk full");
		assertThat(logMap()).doesNotContainKeys("exception", "stacktrace");
	}

	@Test
	void onException_repeated_mostSpecificRuleWins_broadRuleDeclaredFirst() throws Throwable {
		run(new IllegalStateException("boom-MSG"), Hop.of(new OnExceptionBroadRuleFirst()));

		assertThat(logged.get(0).message()).isEqualTo("boom-MSG");    // the IllegalStateException rule, although it is declared second
	}

	@Test
	void onException_repeated_mostSpecificRuleWins_specificRuleDeclaredFirst() throws Throwable {
		run(new IllegalStateException("boom-MSG"), Hop.of(new OnExceptionSpecificRuleFirst()));

		assertThat(logged.get(0).message()).isEqualTo("boom-MSG");    // the same result as when the rules are declared the other way round
	}

	@Test
	void onException_repeated_theBroaderRuleStillAppliesToOtherSubclasses() throws Throwable {
		run(new IllegalArgumentException("boom-MSG"), Hop.of(new OnExceptionBroadRuleFirst()));

		assertThat(logged.get(0).message()).isEmpty();    // only the RuntimeException rule matches
		assertThat(only()).doesNotContain("boom-MSG");
	}

	@Test
	void onException_nearestSuperclassRuleWins_amongSeveralRegardlessOfOrder() throws Throwable {
		run(new PaymentException("card declined"), Hop.of(new OnExceptionNearestSuperclass()));

		assertThat(logged.get(0).message()).isEqualTo("card declined");
		assertThat(logMap()).doesNotContainKeys("exception", "stacktrace");   // RuntimeException's rule, not Exception's
	}

	@Test
	void onException_exactClassRuleBeatsAnyRuleForASuperclass() throws Throwable {
		run(new PaymentException("card declined"), Hop.of(new OnExceptionExactClass()));

		assertThat(logged.get(0).message()).isEqualTo("card declined");
	}

	@Test
	void precedence_globalRules_mostSpecificTypeWins_whateverOrder() throws Throwable {
		ExceptionDetailResolver.setStrategy(ExceptionDetailRules.builder()
			.on(RuntimeException.class, CLASS_NAME)
			.on(IllegalStateException.class, MESSAGE)
			.build());

		run(new IllegalStateException("boom-MSG"), Hop.of(new DefaultDetail()));

		assertThat(logged.get(0).message()).isEqualTo("boom-MSG");
	}

	@Test
	void precedence_globalRuleWithSeveralTypes_appliesToEachListedTypeAndItsSubclasses() throws Throwable {
		ExceptionDetailResolver.setStrategy(ExceptionDetailRules.builder()
			.on(List.of(IOException.class, ValidationException.class), CLASS_NAME)
			.build());

		run(new RequiredFieldException("Field 'email' is required"), Hop.of(new DefaultDetail()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(exceptionOf(logMap())).containsExactly(Map.entry("class", RequiredFieldException.class.getName()));
		assertThat(only()).doesNotContain("email").doesNotContain("\"stacktrace\"");
	}

	@Test
	void onException_ruleForASuperclass_matchesSubclasses() throws Throwable {
		run(new PaymentException("card declined"), Hop.of(new OnExceptionSuperclassRule()));

		assertThat(logged.get(0).message()).isEqualTo("card declined");
	}

	@Test
	void onException_baseRuleWithEmptyDetail_subclassWithoutARuleLogsNothing() throws Throwable {
		run(new SchemaValidationException("Schema is invalid"), Hop.of(new OnExceptionValidationHierarchy()));

		assertThat(logged).isEmpty();
	}

	@Test
	void onException_subclassWithItsOwnRule_isLoggedByThatRuleAndNotTheEmptyBaseRule() throws Throwable {
		run(new FieldValidationException("Field 'email' is invalid"), Hop.of(new OnExceptionValidationHierarchy()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(exceptionOf(logMap())).containsExactly(Map.entry("class", FieldValidationException.class.getName()));
		assertThat(only()).doesNotContain("email");
	}

	@Test
	void onException_subclassOfASubclassWithARule_usesTheNearestRule() throws Throwable {
		run(new RequiredFieldException("Field 'email' is required"), Hop.of(new OnExceptionValidationHierarchy()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(exceptionOf(logMap())).containsExactly(Map.entry("class", RequiredFieldException.class.getName()));
		assertThat(only()).doesNotContain("email");
	}

	@Test
	void onException_fullDetail_messageCauseNodeAndStackTraces() throws Throwable {
		run(new IOException("disk full", new IllegalStateException("device lost")), Hop.of(new OnExceptionFullDetail()));

		Map<String, Object> log = logMap();
		assertThat(log).doesNotContainKey("exception");
		assertThat(traceOf(log)).containsEntry("message", "disk full");
		assertThat(trace(log).get(0)).isEqualTo("java.io.IOException: disk full");
		assertThat(causeOf(log)).containsEntry("message", "device lost");
		assertThat(trace(causeOf(log)).get(0)).isEqualTo("java.lang.IllegalStateException: device lost");
	}

	@Test
	void onException_exceptionDetail_logsMaskedLoggableClassFields() throws Throwable {
		run(new PaymentDeclinedException("Payment declined for order 1042", "1042", "4111111111111111", "05", null),
			Hop.of(new OnExceptionLoggableClass()));

		Map<String, Object> log = logMap();
		assertThat(exceptionOf(log)).containsEntry("message", "Payment declined for order 1042");
		assertThat(log).doesNotContainKey("stacktrace");
		assertThat(node(log, "exception")).containsEntry("cardNumber", "4111********1111").containsEntry("orderId", "1042");
		assertThat(only()).doesNotContain("4111111111111111");
	}

	@Test
	void onException_differentRulesPerType_ioExceptionGetsClassNameOnly() throws Throwable {
		run(new IOException("disk-MSG"), Hop.of(new OnExceptionPerType()));

		assertThat(logged.get(0).message()).isEmpty();
		assertThat(only()).doesNotContain("disk-MSG").doesNotContain("stacktrace");
	}

	@Test
	void onException_differentRulesPerType_paymentExceptionGetsMessageAndStackTrace() throws Throwable {
		run(new PaymentException("card declined"), Hop.of(new OnExceptionPerType()));

		Map<String, Object> log = logMap();
		assertThat(logged.get(0).message()).isEmpty();
		assertThat(log).doesNotContainKey("exception");
		assertThat(traceOf(log)).containsEntry("message", "card declined");
		assertThat(trace(log).get(0)).endsWith("PaymentException: card declined");
	}

	@Test
	void onException_overridesAnEmptyLogException_forTheMatchingType() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new OnExceptionOverEmptyLogException()));

		assertThat(logged.get(0).message()).isEqualTo("boom");
	}

	@Test
	void onException_nonMatchingTypeFallsBackToAnEmptyLogException_nothingLogged() throws Throwable {
		run(new IOException("disk"), Hop.of(new OnExceptionOverEmptyLogException()));

		assertThat(logged).isEmpty();
	}

	@Test
	void onException_classNameAndMessage_classInExceptionAndMessageInLog() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new OnExceptionClassNameAndMessage()));

		assertThat(logged.get(0).message()).isEqualTo("boom");
		assertThat(exceptionOf(logMap())).containsExactly(Map.entry("class", "java.lang.IllegalStateException"));    // the message is the log message
	}

	@Test
	void onException_parentOptsInWithEmptyDetail_onlyTheChildShowsTheException() throws Throwable {
		run(new PaymentException("card declined"), Hop.of(new OnExceptionParentEmptyDetail()), Hop.of(new MessageInException()));

		assertThat(logged).hasSize(1);
		assertThat(logged.get(0).message()).isEmpty();    // the child's message is in its exception object
		assertThat(countOccurrences(only(), "\"exception\":{")).isEqualTo(1);    // the child's; the parent logs nothing for it
	}

	@Test
	void onException_parentOptsInWithDifferentDetail_eachItemUsesItsOwnDetail() throws Throwable {
		run(new PaymentException("card declined"), Hop.of(new OnExceptionParentClassName()), Hop.of(new MessageInException()));

		Map<String, Object> log = logMap();
		assertThat(exceptionOf(log)).containsEntry("class", PaymentException.class.getName());    // parent: class name
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> called = (List<Map<String, Object>>) log.get("called");
		assertThat(exceptionOf(called.get(0))).containsEntry("message", "card declined");           // child: message
		assertThat(logged.get(0).message()).isEmpty();
	}

	@Test
	void onException_parentRuleForAnotherType_doesNotOptIn_childExceptionStaysOnTheChild() throws Throwable {
		run(new PaymentException("card declined"), Hop.of(new OnExceptionParentOtherType()), Hop.of(new MessageInException()));

		assertThat(countOccurrences(only(), "\"exception\":{")).isEqualTo(1);
		assertThat(logMap()).doesNotContainKey("exception");
	}

	// ---- parent / child dedupe -----------------------------------------------------------------

	@Test
	void parentPropagatesChildException_loggedOnceAtChild() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new DefaultDetail()), Hop.of(new MessageInException()));

		assertThat(logged).hasSize(1);
		assertThat(only()).contains("\"called\"").contains("\"exception\":{\"message\":\"boom\"}");
		assertThat(countOccurrences(only(), "\"exception\":{")).isEqualTo(1);
	}

	@Test
	void parentWithMatchingOnException_exceptionNodeOnBothItems() throws Throwable {
		run(new PaymentException("card declined"), Hop.of(new OnExceptionMessageForPayment()), Hop.of(new MessageInException()));

		assertThat(logged).hasSize(1);
		assertThat(logged.get(0).message()).isEmpty();    // the message is in both exception objects
		assertThat(countOccurrences(only(), "\"exception\":{")).isEqualTo(2);    // recorded on the child and the parent
	}

	@Test
	void parentWrapsChildException_wrapperLoggedByParentAndChildKeepsOriginal() throws Throwable {
		run(new PaymentException("card declined"),
			Hop.wrapping(new MessageInException(), t -> new RuntimeException("order failed", t)),
			Hop.of(new MessageInException()));

		assertThat(countOccurrences(only(), "\"exception\":{")).isEqualTo(2);
		assertThat(only()).contains("order failed").contains("card declined");
	}

	@Test
	void parentThrowsUnrelatedExceptionWithoutCause_childDetailsStillLogged() throws Throwable {
		run(new PaymentException("card declined"),
			Hop.wrapping(new MessageInException(), t -> new IllegalStateException("order failed")),    // no cause: child exception is dropped
			Hop.of(new MessageAndCause()));

		assertThat(logged).hasSize(1);
		assertThat(logged.get(0).message()).isEmpty();    // both messages are in the output already
		Map<String, Object> log = logMap();
		assertThat(exceptionOf(log)).containsEntry("message", "order failed");                  // the parent's own exception
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> called = (List<Map<String, Object>>) log.get("called");
		assertThat(traceOf(called.get(0))).containsEntry("message", "card declined");            // the child's exception is still logged under the child
	}

	@Test
	void childWithEmptyDetailParentThrowsUnrelatedException_onlyParentExceptionLogged() throws Throwable {
		run(new PaymentException("card-secret"),
			Hop.wrapping(new MessageInException(), t -> new IllegalStateException("order failed")),
			Hop.of(new NoDetail()));

		assertThat(logged).hasSize(1);
		assertThat(exceptionOf(logMap())).containsEntry("message", "order failed");
		assertThat(only()).doesNotContain("card-secret");
	}

	@Test
	void exceptionPropagatesThroughTwoParents_loggedOnce() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new DefaultDetail()), Hop.of(new DefaultDetail()), Hop.of(new MessageInException()));

		assertThat(countOccurrences(only(), "\"exception\":{")).isEqualTo(1);
	}

	@Test
	void childWithEmptyDetailPropagatesThroughPlainParent_nothingLoggedAtAll() throws Throwable {
		run(new IllegalStateException("boom"), Hop.of(new DefaultDetail()), Hop.of(new NoDetail()));

		assertThat(logged).isEmpty();
	}

	@Test
	void childWithEmptyDetailWrappedByParent_wrapperIsLogged() throws Throwable {
		run(new IllegalStateException("inner-boom"),
			Hop.wrapping(new MessageInException(), t -> new RuntimeException("outer failed", t)),
			Hop.of(new NoDetail()));

		assertThat(exceptionOf(logMap())).containsEntry("message", "outer failed");
	}

	@Test
	void globalRuleDoesNotMakeParentRerecordChildException() throws Throwable {
		ExceptionDetailResolver.setStrategy(ExceptionDetailRules.builder().on(IllegalStateException.class, MESSAGE, EXCEPTION).build());

		run(new IllegalStateException("boom"), Hop.of(new DefaultDetail()), Hop.of(new DefaultDetail()));

		assertThat(countOccurrences(only(), "\"exception\":{")).isEqualTo(1);
	}

	// ---- @LoggableClass exceptions -------------------------------------------------------------

	@Test
	void loggableClassException_default_classMessageAndExceptionFieldsLoggedTogether() throws Throwable {
		run(new SecretException("X-42"), Hop.of(new DefaultDetail()));

		assertThat(only())
			.contains("\"exception\":{\"class\":\"" + SecretException.class.getName()
				+ "\",\"message\":\"secret failure\",\"code\":\"X-42\"}");
	}

	@Test
	void loggableClassException_exceptionOnly_fieldsWithoutClassOrMessage() throws Throwable {
		run(new SecretException("X-42"), Hop.of(new ExceptionFieldsOnly()));

		assertThat(only()).contains("\"exception\":{\"code\":\"X-42\"}")
			.doesNotContain("secret failure").doesNotContain("SecretException");
	}

	@Test
	void loggableClassException_messageOnly_messageWithoutFields() throws Throwable {
		run(new SecretException("X-42"), Hop.of(new MessageOnly()));

		assertThat(logged.get(0).message()).isEqualTo("secret failure");
		assertThat(only()).doesNotContain("\"exception\"").doesNotContain("X-42");
	}

	@Test
	void loggableClassException_classNameOnly_fieldsAreNotLogged() throws Throwable {
		run(new SecretException("X-42"), Hop.of(new ClassNameOnly()));

		assertThat(only()).contains("\"exception\":{\"class\":\"" + SecretException.class.getName() + "\"}")
			.doesNotContain("secret failure").doesNotContain("X-42");
	}

	private static int countOccurrences(String s, String sub) {
		int n = 0;
		for (int i = s.indexOf(sub); i >= 0; i = s.indexOf(sub, i + sub.length())) {
			n++;
		}
		return n;
	}
}
