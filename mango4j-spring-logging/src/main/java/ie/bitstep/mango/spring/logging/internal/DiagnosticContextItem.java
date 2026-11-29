package ie.bitstep.mango.spring.logging.internal;

import ie.bitstep.mango.logging.LogUtils;

import ie.bitstep.mango.logging.internal.LoggerMapper;
import ie.bitstep.mango.logging.internal.ToLoggable;

import ie.bitstep.mango.spring.aop.MethodInfo;
import ie.bitstep.mango.logging.LogUtils;
import ie.bitstep.mango.logging.annotations.ExceptionDetail;
import ie.bitstep.mango.logging.annotations.LoggableClass;
import ie.bitstep.mango.spring.logging.config.DiagnosticLifecycleLogger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Diagnostic context item related to a single method.
 */
public class DiagnosticContextItem implements ToLoggable {

	private static final Logger LOGGER = LoggerFactory.getLogger(DiagnosticContextItem.class);

	public static final String KEY_SOURCE = "source";
	public static final String KEY_SOURCE_PACKAGE = "package";
	public static final String KEY_SOURCE_CLASS = "class";
	public static final String KEY_SOURCE_METHOD = "method";
	public static final String KEY_SOURCE_LINE = "line";
	public static final String KEY_PARAMS = "params";
	public static final String KEY_CALLED = "called";
	public static final String KEY_RESPONSE = "response";
	public static final String KEY_RESPONSE_STATUS = "responsestatus";
	public static final String KEY_EXCEPTION = "exception";
	public static final String KEY_EXCEPTION_CLASS = "class";
	public static final String KEY_EXCEPTION_MESSAGE = "message";

	/** Maximum number of nested {@code cause} levels logged inside {@code stacktrace}. */
	public static final int MAX_CAUSE_DEPTH = 5;
	public static final String KEY_STACK_TRACE = "stacktrace";
	public static final String KEY_RESPONSE_TIME = "responsetime";

	private MethodInfo methodInfo;
	private final Map<String, Object> values = new LinkedHashMap<>();
	private final Map<String, Object> resultValues = new LinkedHashMap<>();
	private Throwable throwable;

	/** An exception that passed through this item but was deliberately not recorded (already recorded by a child). Never serialised. */
	private Throwable propagatedThrowable;
	private boolean isFinalMethodInfo = true;
	private boolean isWithExternalExceptionHandler;

	private final WeakReference<DiagnosticContextItem> parent;
	private final List<DiagnosticContextItem> children = new ArrayList<>();

	public DiagnosticContextItem(MethodInfo methodInfo, DiagnosticContextItem parent) {
		this.methodInfo = methodInfo;
		this.parent = parent != null ? new WeakReference<>(parent) : null;

		DiagnosticLifecycleLogger.logInfo(LOGGER, "DiagnosticContextItem CREATED: @{} | Parent: {} | Method: {}",
			System.identityHashCode(this),
			parent != null ? "@" + System.identityHashCode(parent) : "null",
			methodInfo != null ? methodInfo.getSimpleClassName() + "." + methodInfo.getMethodName() : "null");
	}

	public String getName() {
		return methodInfo.getSimpleClassName() + "." + methodInfo.getMethodName();
	}

	public MethodInfo getMethodInfo() {
		return methodInfo;
	}

	public DiagnosticContextItem setMethodInfo(MethodInfo methodInfo) {
		this.methodInfo = methodInfo;
		return this;
	}

	public boolean isFinalMethodInfo() {
		return isFinalMethodInfo;
	}

	public DiagnosticContextItem setFinalMethodInfo(boolean finalMethodInfo) {
		isFinalMethodInfo = finalMethodInfo;
		return this;
	}

	public Map<String, Object> getValues() {
		return values;
	}

	public Object getValue(String key) {
		return values.get(key);
	}

	public boolean containsKey(String key) {
		return values.containsKey(key);
	}

	public DiagnosticContextItem putValue(String key, Object value) {
		// ideally, we need to clone the value to ensure its immutability,
		// but for now we'll just convert the value into the map which is mostly immutable
		values.put(key, LoggerMapper.toLoggable(value));
		return this;
	}

	public DiagnosticContextItem addValue(String key, Object value) {
		@SuppressWarnings("unchecked")
		List<Object> list = (List<Object>) values.computeIfAbsent(key, k -> new ArrayList<>());
		list.add(LoggerMapper.toLoggable(value));
		return this;
	}

	public DiagnosticContextItem mapValue(String key, String name, Object value) {
		@SuppressWarnings("unchecked")
		Map<String, Object> map = (Map<String, Object>) values.computeIfAbsent(key, k -> new LinkedHashMap<>());
		map.put(name, LoggerMapper.toLoggable(value));
		return this;
	}

	public Map<String, Object> getResultValues() {
		return resultValues;
	}

	public Object getResultValue(String key) {
		return resultValues.get(key);
	}

	public DiagnosticContextItem putResultValue(String key, Object value) {
		resultValues.put(key, LoggerMapper.toLoggable(value));
		return this;
	}

	public Throwable getThrowable() {
		return throwable;
	}

	public Throwable getPropagatedThrowable() {
		return propagatedThrowable;
	}

	public DiagnosticContextItem putPropagatedThrowable(Throwable propagatedThrowable) {
		this.propagatedThrowable = propagatedThrowable;
		return this;
	}

	public DiagnosticContextItem putThrowable(Throwable throwable) {
		this.throwable = throwable;
		return this;
	}

	public boolean isWithExternalExceptionHandler() {
		return isWithExternalExceptionHandler;
	}

	public DiagnosticContextItem setWithExternalExceptionHandler(boolean withExternalExceptionHandler) {
		this.isWithExternalExceptionHandler = withExternalExceptionHandler;
		return this;
	}

	public DiagnosticContextItem getParent() {
		return parent != null ? parent.get() : null;
	}

	public boolean hasParent() {
		return parent != null && parent.get() != null;
	}


	public List<DiagnosticContextItem> getChildren() {
		return children;
	}

	public void addChild(DiagnosticContextItem child) {
		int maxChildren = DiagnosticLifecycleLogger.getMaxChildren();
		int currentSize = children.size();

		if (currentSize >= maxChildren) {
			DiagnosticContextItem parentItem = parent != null ? parent.get() : null;
			String methodName = methodInfo != null ? methodInfo.getSimpleClassName() + "." + methodInfo.getMethodName() : null;
			DiagnosticLifecycleLogger.logMaxChildrenExceeded(LOGGER, this, currentSize, maxChildren, parentItem, methodName);
		}

		children.add(child);
	}

	/**
	 * Breaks circular references between parent and children to allow proper garbage collection.
	 * This method recursively clears all children and their data to prevent memory leaks.
	 * Should be called before discarding the diagnostic context tree.
	 */
	public void clearReferences() {
		DiagnosticContextItem parentItem = parent != null ? parent.get() : null;
		DiagnosticLifecycleLogger.logInfo(LOGGER, "DiagnosticContextItem CLEARING: @{} | Parent: {} | Children: {} | Method: {}",
			System.identityHashCode(this),
			parentItem != null ? "@" + System.identityHashCode(parentItem) : "null",
			children.size(),
			methodInfo != null ? methodInfo.getSimpleClassName() + "." + methodInfo.getMethodName() : "null");

		// Clear children recursively (depth-first to avoid stack overflow on wide trees)
		for (DiagnosticContextItem child : children) {
			child.clearReferences();
		}
		children.clear();

		// Clear collections that may hold references
		values.clear();
		resultValues.clear();

		// Clear throwable reference
		throwable = null;
		propagatedThrowable = null;

		// Note: parent is a WeakReference and will be automatically garbage collected
		// Clearing children breaks the strong reference chain from parent → child

		DiagnosticLifecycleLogger.logInfo(LOGGER, "DiagnosticContextItem CLEARED: @{}", System.identityHashCode(this));
	}


	/** where the logged method is: its package, class and name, and the line it starts on when known */
	private Map<String, Object> sourceNode() {
		Map<String, Object> source = new LinkedHashMap<>();
		String packageName = methodInfo.getSourcePackageName();
		if (packageName != null && !packageName.isEmpty()) {
			source.put(KEY_SOURCE_PACKAGE, packageName);
		}
		source.put(KEY_SOURCE_CLASS, methodInfo.getSourceSimpleClassName());
		source.put(KEY_SOURCE_METHOD, methodInfo.getMethodName());
		Integer line = methodInfo.getLineNumber();
		if (line != null) {
			source.put(KEY_SOURCE_LINE, line);
		}
		return source;
	}

	@Override
	public Map<String, Object> toLoggable() {
		Map<String, Object> loggable = new LinkedHashMap<>();
		loggable.put(KEY_SOURCE, sourceNode());
		loggable.putAll(getValues());    // already converted to loggables
		if (!getChildren().isEmpty()) {
			loggable.put(KEY_CALLED, LoggerMapper.toLoggable(getChildren()));
		}
		if (throwable != null) {
			Set<ExceptionDetail> details = ExceptionDetailResolver.resolve(methodInfo, throwable);

			if (!details.isEmpty()) {
				loggable.putAll(throwableNode(throwable, details));
			}
		}

		loggable.putAll(getResultValues());        // already converted to loggables

		return loggable;
	}

	/**
	 * What to log about the thrown exception: {@code exception} and {@code stacktrace}.
	 * {@code exception} holds the {@code class} (CLASS_NAME), the {@code message} (EXCEPTION with MESSAGE) and the
	 * loggable fields of a {@code @LoggableClass} exception (EXCEPTION). The stack trace is an object ({@code exception} = class,
	 * {@code message} with MESSAGE, {@code frames}) and, with CAUSE, a nested {@code cause} of the same shape, at most
	 * {@link #MAX_CAUSE_DEPTH} levels deep. CAUSE has no effect without STACK_TRACE.
	 */
	private static Map<String, Object> throwableNode(Throwable t, Set<ExceptionDetail> details) {
		Map<String, Object> node = new LinkedHashMap<>();

		Map<String, Object> exception = exceptionNode(t, details);
		if (!exception.isEmpty()) {
			node.put(KEY_EXCEPTION, exception);
		}

		if (details.contains(ExceptionDetail.STACK_TRACE)) {
			node.put(KEY_STACK_TRACE, LogUtils.getStackTraceNode(t, details.contains(ExceptionDetail.MESSAGE),
				details.contains(ExceptionDetail.CAUSE) ? MAX_CAUSE_DEPTH : 0));
		}

		return node;
	}

	/**
	 * {@code {"class": "<fqcn>", "message": "...", <loggable fields...>}}: the class with CLASS_NAME, the message with
	 * EXCEPTION and MESSAGE (when the exception has one) and the fields of a {@code @LoggableClass} exception with
	 * EXCEPTION. A loggable field that happens to be called "class" or "message" does not override them.
	 */
	private static Map<String, Object> exceptionNode(Throwable t, Set<ExceptionDetail> details) {
		Map<String, Object> exception = new LinkedHashMap<>();

		if (details.contains(ExceptionDetail.CLASS_NAME)) {
			exception.put(KEY_EXCEPTION_CLASS, t.getClass().getName());
		}

		// the message goes into the exception object with EXCEPTION and into the stack trace with STACK_TRACE; with
		// neither it is the log message instead (see DiagnosticContextLogger)
		if (details.contains(ExceptionDetail.EXCEPTION) && details.contains(ExceptionDetail.MESSAGE)) {
			String message = ExceptionDetailResolver.message(t);
			if (message != null) {
				exception.put(KEY_EXCEPTION_MESSAGE, message);
			}
		}

		if (details.contains(ExceptionDetail.EXCEPTION) && t.getClass().getAnnotation(LoggableClass.class) != null) {
			Object fields = LoggerMapper.toLoggable(t);
			if (fields instanceof Map<?, ?> map) {
				map.forEach((k, v) -> exception.putIfAbsent(String.valueOf(k), v));
			}
		}
		return exception;
	}
}
