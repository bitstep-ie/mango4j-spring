package ie.bitstep.mango.spring.aop;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.asm.ClassReader;
import org.springframework.asm.ClassVisitor;
import org.springframework.asm.Label;
import org.springframework.asm.MethodVisitor;
import org.springframework.asm.SpringAsmInfo;
import org.springframework.asm.Type;
import org.springframework.core.annotation.AnnotationUtils;

import java.lang.annotation.Annotation;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Objects;

/**
 *
 */
public class MethodInfo {
	@JsonIgnore
	private final Method method;

	@JsonIgnore
	private final Class<?> targetClass;

	@JsonProperty("class")
	private String canonicalClassName;

	@JsonProperty("name")
	private String methodName;

	@JsonIgnore
	private Logger logger;

	@JsonIgnore
	private volatile boolean sourceResolved;

	@JsonIgnore
	private String sourceClassName;

	@JsonIgnore
	private String sourcePackageName;

	@JsonIgnore
	private Integer lineNumber;

	public MethodInfo(ProceedingJoinPoint joinPoint) {
		this(joinPoint.getTarget().getClass(), ((MethodSignature) joinPoint.getSignature()).getMethod());
	}

	/**
	 * @param targetClass
	 * @param method
	 */
	public MethodInfo(Class<?> targetClass, Method method) {
		this.method = method;
		this.targetClass = targetClass;

		if (method != null) {
			this.canonicalClassName = this.targetClass.getCanonicalName();
			this.logger = LoggerFactory.getLogger(this.targetClass);
			methodName = method.getName();
		}
	}

	/**
	 * The fully qualified name of the class that declares the code that runs: the target class, or the superclass that
	 * declares the method when it is inherited. This is what a stack frame for the method shows.
	 *
	 * @return the binary class name, for example {@code com.acme.Orders$Line}, or {@code null} when there is no method
	 */
	@JsonIgnore
	public String getSourceClassName() {
		resolveSource();
		return sourceClassName;
	}

	/**
	 * The package of {@link #getSourceClassName()}.
	 *
	 * @return the package name, empty for a class in the default package, or {@code null} when there is no method
	 */
	@JsonIgnore
	public String getSourcePackageName() {
		resolveSource();
		return sourcePackageName;
	}

	/**
	 * The name of {@link #getSourceClassName()} without its package; a nested class keeps its outer class, as in
	 * {@code Outer$Inner}.
	 *
	 * @return the class name without the package, or {@code null} when there is no method
	 */
	@JsonIgnore
	public String getSourceSimpleClassName() {
		resolveSource();
		if (sourceClassName == null) {
			return null;
		}
		return sourcePackageName.isEmpty() ? sourceClassName : sourceClassName.substring(sourcePackageName.length() + 1);
	}

	/**
	 * The first line of the method in its source file: the lowest line number the compiler recorded for the method.
	 * It lets you tell which version of the code is running, because the number moves when the code above it changes.
	 *
	 * @return the line number, or {@code null} when the class was compiled without line numbers or its bytes cannot be read
	 */
	@JsonIgnore
	public Integer getLineNumber() {
		resolveSource();
		return lineNumber;
	}

	private void resolveSource() {
		if (sourceResolved || method == null) {
			return;
		}
		Method implementation = AopUtils.getMostSpecificMethod(method, targetClass);
		sourceClassName = implementation.getDeclaringClass().getName();
		sourcePackageName = implementation.getDeclaringClass().getPackageName();
		lineNumber = firstLine(implementation);
		sourceResolved = true;
	}

	private static Integer firstLine(Method implementation) {
		Class<?> declaring = implementation.getDeclaringClass();
		String resource = declaring.getName().replace('.', '/') + ".class";
		ClassLoader loader = declaring.getClassLoader();
		try (InputStream in = loader != null ? loader.getResourceAsStream(resource) : ClassLoader.getSystemResourceAsStream(resource)) {
			if (in == null) {
				return null;
			}
			String name = implementation.getName();
			String descriptor = Type.getMethodDescriptor(implementation);
			int[] lowest = {Integer.MAX_VALUE};
			new ClassReader(in).accept(new ClassVisitor(SpringAsmInfo.ASM_VERSION) {
				@Override
				public MethodVisitor visitMethod(int access, String methodName, String methodDescriptor, String signature, String[] exceptions) {
					if (!name.equals(methodName) || !descriptor.equals(methodDescriptor)) {
						return null;
					}
					return new MethodVisitor(SpringAsmInfo.ASM_VERSION) {
						@Override
						public void visitLineNumber(int line, Label start) {
							lowest[0] = Math.min(lowest[0], line);
						}
					};
				}
			}, ClassReader.SKIP_FRAMES);
			return lowest[0] == Integer.MAX_VALUE ? null : lowest[0];
		} catch (Exception e) {    // NOSONAR a missing line number must never break logging
			return null;
		}
	}

	/**
	 * @return
	 */
	public Method getMethod() {
		return method;
	}

	/**
	 * @param annotationClass
	 * @param <T>
	 * @return
	 */
	public <T extends Annotation> T getDeclaredAnnotation(Class<T> annotationClass) {
		return method != null ? AnnotationUtils.findAnnotation(method, annotationClass) : null;
	}

	public <T extends Annotation> boolean hasDeclaredAnnotation(Class<T> annotationClass) {
		return method != null && AnnotationUtils.findAnnotation(method, annotationClass) != null;
	}

	/**
	 * @return
	 */
	@JsonIgnore
	public Annotation[][] getParameterAnnotations() {
		return method.getParameterAnnotations();
	}

	/**
	 * @return
	 */
	@JsonIgnore
	public Annotation[] getAnnotations() {
		return method.getAnnotations();
	}

	/**
	 * @return
	 */
	public Class<?> getTargetClass() {
		return targetClass;
	}

	/**
	 * @return
	 */
	public String getCanonicalClassName() {
		return canonicalClassName;
	}


	@JsonIgnore
	public String getSimpleClassName() {
		return targetClass.getSimpleName();
	}

	/**
	 * @return
	 */
	public String getMethodName() {
		return methodName;
	}

	public Logger logger() {
		return logger;
	}

	@Override
	public String toString() {
		return getSimpleClassName() + "." + getMethodName();
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (o == null || getClass() != o.getClass()) return false;
		MethodInfo that = (MethodInfo) o;
		return Objects.equals(method, that.method) &&
			Objects.equals(targetClass, that.targetClass);
	}

	@Override
	public int hashCode() {
		return Objects.hash(method, targetClass);
	}
}
