package ie.bitstep.mango.spring.aop;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class MethodInfoSourceTest {

	interface Service {
		void work();
	}

	static class Base {
		public int inherited() {
			return new Throwable().getStackTrace()[0].getLineNumber();    // the first line of this method
		}
	}

	static class Impl extends Base implements Service {
		@Override
		public void work() {
		}

		public int ownLine() {
			return new Throwable().getStackTrace()[0].getLineNumber();    // the first line of this method
		}

		public int overloaded(int a) {
			return new Throwable().getStackTrace()[0].getLineNumber();    // the first line of this method
		}

		public int overloaded(String a) {
			return new Throwable().getStackTrace()[0].getLineNumber();    // the first line of this method
		}
	}

	private static MethodInfo info(Class<?> target, Method method) {
		return new MethodInfo(target, method);
	}

	@Test
	void lineNumber_isTheFirstLineOfTheMethod() throws Exception {
		Impl impl = new Impl();

		int expected = impl.ownLine();

		assertThat(info(Impl.class, Impl.class.getMethod("ownLine")).getLineNumber()).isEqualTo(expected);
	}

	@Test
	void lineNumber_isFoundForTheRightOverload() throws Exception {
		Impl impl = new Impl();

		assertThat(info(Impl.class, Impl.class.getMethod("overloaded", int.class)).getLineNumber()).isEqualTo(impl.overloaded(1));
		assertThat(info(Impl.class, Impl.class.getMethod("overloaded", String.class)).getLineNumber()).isEqualTo(impl.overloaded("x"));
	}

	@Test
	void inheritedMethod_sourceClassIsTheClassThatDeclaresIt() throws Exception {
		MethodInfo info = info(Impl.class, Impl.class.getMethod("inherited"));

		assertThat(info.getSourceClassName()).isEqualTo(Base.class.getName());
		assertThat(info.getLineNumber()).isEqualTo(new Impl().inherited());
	}

	@Test
	void interfaceMethod_resolvesToTheImplementation() throws Exception {
		MethodInfo info = info(Impl.class, Service.class.getMethod("work"));

		assertThat(info.getSourceClassName()).isEqualTo(Impl.class.getName());
		assertThat(info.getLineNumber()).isNotNull().isPositive();
	}

	@Test
	void sourceClassName_isTheFullyQualifiedBinaryName() throws Exception {
		assertThat(info(Impl.class, Impl.class.getMethod("ownLine")).getSourceClassName())
			.isEqualTo("ie.bitstep.mango.spring.aop.MethodInfoSourceTest$Impl");
	}

	@Test
	void package_andClassAreSplit_andANestedClassKeepsItsOuterClass() throws Exception {
		MethodInfo info = info(Impl.class, Impl.class.getMethod("ownLine"));

		assertThat(info.getSourcePackageName()).isEqualTo("ie.bitstep.mango.spring.aop");
		assertThat(info.getSourceSimpleClassName()).isEqualTo("MethodInfoSourceTest$Impl");
	}

	@Test
	void classInTheDefaultPackage_hasAnEmptyPackageAndTheWholeNameAsClass() throws Exception {
		Class<?> inDefaultPackage = Class.forName("DefaultPackageFixture", true, getClass().getClassLoader());
		MethodInfo info = info(inDefaultPackage, inDefaultPackage.getMethod("run"));

		assertThat(info.getSourcePackageName()).isEmpty();
		assertThat(info.getSourceSimpleClassName()).isEqualTo("DefaultPackageFixture");
	}

	@Test
	void noMethod_hasNoSource() {
		MethodInfo info = new MethodInfo(Impl.class, null);

		assertThat(info.getSourceClassName()).isNull();
		assertThat(info.getSourcePackageName()).isNull();
		assertThat(info.getSourceSimpleClassName()).isNull();
		assertThat(info.getLineNumber()).isNull();
	}

	@Test
	void lineNumber_isNullWhenTheClassBytesCannotBeRead() throws Exception {
		Class<?> generated = java.lang.reflect.Proxy.getProxyClass(getClass().getClassLoader(), Service.class);
		Method method = generated.getMethod("work");

		assertThat(info(generated, method).getLineNumber()).isNull();    // no class file to read, and logging must not fail
	}

	@Test
	void sourceIsResolvedOnce() throws Exception {
		MethodInfo info = info(Impl.class, Impl.class.getMethod("ownLine"));

		assertThat(info.getLineNumber()).isSameAs(info.getLineNumber());
	}
}
