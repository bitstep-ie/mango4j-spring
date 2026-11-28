package ie.bitstep.mango.spring.logging.internal;


import ie.bitstep.mango.logging.internal.LoggerMapper;

import ie.bitstep.mango.spring.aop.ThrowableInfo;
import ie.bitstep.mango.logging.LogUtils;
import ie.bitstep.mango.logging.adapter.LoggerAdapter;
import ie.bitstep.mango.logging.annotations.ExceptionDetail;
import ie.bitstep.mango.logging.annotations.LoggableMethod;
import ie.bitstep.mango.spring.logging.dc.DiagnosticContext;
import ie.bitstep.mango.spring.logging.level.ExceptionLogLevelStrategy;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class DiagnosticContextLogger {

	// DO NOT MAKE THIS FINAL, tests replace with mock via reflection
	static Logger logger = LoggerFactory.getLogger(DiagnosticContextLogger.class);
	private final LoggerAdapter loggerAdapter;
	private final ExceptionLogLevelStrategy exceptionLogLevelStrategy;

	private static boolean enabled = true; // Default: enabled for backward compatibility

	/**
	 * Set whether diagnostic context logging (entry/exit) is enabled.
	 * When disabled, no entry/exit logging will occur regardless of LoggerAdapter settings.
	 *
	 * @param enabled true to enable diagnostic context logging, false to disable
	 */
	public static void setEnabled(boolean enabled) {
		DiagnosticContextLogger.enabled = enabled;
	}

	/**
	 * Check if diagnostic context logging is enabled.
	 *
	 * @return true if diagnostic context logging is enabled
	 */
	public static boolean isEnabled() {
		return enabled;
	}

	void logEntry(DiagnosticContextItem dci) {
		if (!enabled) {
			return;
		}

		try {
			Logger dciLogger = getLogger(dci);
			if (loggerAdapter.isLogEntryEnabled(dciLogger)) {
				loggerAdapter.logEntry(dciLogger, LoggerMapper.toLoggable(dci));
			}
		} catch (Exception e) {
			logger.error("Failed to log method entry", e);
		}
	}

	public void logExitOrException(LoggableMethod loggableMethod, DiagnosticContext dc) {
		List<ThrowableInfo> thrown = dc.getThrown();

		if (!thrown.isEmpty()) {
			logException(loggableMethod, dc, thrown);
		} else {
			logExit(dc);
		}
	}

	void logExit(DiagnosticContext dc) {
		if (!enabled) {
			return;
		}

		try {
			Logger dcLogger = getLogger(dc.getRootItem());
			if (loggerAdapter.isLogExitEnabled(dcLogger)) {
				loggerAdapter.logExit(dcLogger, LoggerMapper.toLoggable(dc));
			}
		} catch (Exception e) {
			logger.error("Failed to log method exit", e);
		}
	}

	void logException(LoggableMethod loggableMethod, DiagnosticContext dc, List<ThrowableInfo> thrown) {
		if (!enabled) {
			return;
		}

		try {
			// exceptions whose resolved detail is empty are not logged at all
			List<ThrowableInfo> toLog = thrown.stream()
				.filter(ti -> !ExceptionDetailResolver.resolve(ti.getMethodInfo(), ti.getThrowable()).isEmpty())
				.toList();

			if (toLog.isEmpty()) {
				return;
			}

			Logger dcLogger = getLogger(dc.getRootItem());

			Level logLevel = toLog.stream()
				.map(ti -> exceptionLogLevelStrategy.getLogLevel(ti.getThrowable(), ti.getMethodInfo()))
				.max(Comparator.reverseOrder())
				.orElse(Level.INFO);

			loggerAdapter.logException(dcLogger,
				logLevel,
				LoggerMapper.toLoggable(dc),
				logMessage(toLog));
		} catch (Exception e) {
			logger.error("Failed to log exception", e);
		}
	}

	/**
	 * The text of the log entry: the message of the first exception, in the order they were recorded, whose message
	 * would otherwise not be logged. MESSAGE puts the message into the {@code exception} object (with EXCEPTION) and
	 * into the {@code stacktrace} (with STACK_TRACE); an exception that selects MESSAGE but neither of those has
	 * nowhere to put it, so it becomes the log message. Messages are not joined. An exception that does not select
	 * MESSAGE never contributes, so an entry without such an exception has an empty text.
	 */
	private static String logMessage(List<ThrowableInfo> logged) {
		return logged.stream()
			.map(ti -> messageWithoutContainer(ti))
			.filter(Objects::nonNull)
			.findFirst()
			.map(LogUtils::toLogSafeValue)
			.orElse("");
	}

	private static String messageWithoutContainer(ThrowableInfo ti) {
		Set<ExceptionDetail> detail = ExceptionDetailResolver.resolve(ti.getMethodInfo(), ti.getThrowable());
		boolean hasContainer = detail.contains(ExceptionDetail.EXCEPTION) || detail.contains(ExceptionDetail.STACK_TRACE);
		return detail.contains(ExceptionDetail.MESSAGE) && !hasContainer ? ExceptionDetailResolver.message(ti.getThrowable()) : null;
	}

	Logger getLogger(DiagnosticContextItem dci) {
		return (dci != null && dci.getMethodInfo() != null) ? dci.getMethodInfo().logger() : logger;
	}
}
