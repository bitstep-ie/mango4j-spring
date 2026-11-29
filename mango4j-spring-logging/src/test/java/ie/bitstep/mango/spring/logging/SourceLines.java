package ie.bitstep.mango.spring.logging;

import java.util.regex.Pattern;

/**
 * Test helper: the {@code source} node of a log entry has the line the method starts on, which moves whenever the test
 * source above it is edited. This removes it, so a test can compare the class and the method name, and leaves the
 * stack trace {@code line} values alone.
 */
public final class SourceLines {

	private static final Pattern SOURCE_LINE = Pattern.compile("(\"source\":\\{[^{}]*?),\"line\":\\d+");

	private SourceLines() {
	}

	public static String strip(String json) {
		return SOURCE_LINE.matcher(json).replaceAll("$1");
	}
}
