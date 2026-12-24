package dev.fenruko.deathwaypoint.client;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import org.jspecify.annotations.Nullable;

/**
 * Tiny defensive reflection helpers.
 *
 * <p>Used only for optional vanilla accessors whose names could drift
 * between Minecraft versions (death cause, current-server identity).
 * Every failure is swallowed ({@code null}) so a rename degrades a nicety
 * instead of crashing the game. Compile-time code never depends on these.
 */
final class Reflect {
	private Reflect() {
	}

	/** Invokes a public no-arg method by name; null on any failure. */
	static @Nullable Object callNoArg(@Nullable Object target, String methodName) {
		if (target == null || methodName == null) {
			return null;
		}
		try {
			Method m = target.getClass().getMethod(methodName);
			m.setAccessible(true);
			return m.invoke(target);
		} catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException | RuntimeException ex) {
			return null;
		}
	}

	/** Invokes a public one-arg method by name; null on any failure. */
	static @Nullable Object callOneArg(@Nullable Object target, String methodName, Object arg) {
		if (target == null || methodName == null || arg == null) {
			return null;
		}
		try {
			for (Method m : target.getClass().getMethods()) {
				if (m.getName().equals(methodName) && m.getParameterCount() == 1) {
					m.setAccessible(true);
					return m.invoke(target, arg);
				}
			}
		} catch (IllegalAccessException | InvocationTargetException | RuntimeException ex) {
			return null;
		}
		return null;
	}

	/** Reads a public field by name; null on any failure. */
	static @Nullable Object field(@Nullable Object target, String fieldName) {
		if (target == null || fieldName == null) {
			return null;
		}
		try {
			Field f = target.getClass().getField(fieldName);
			f.setAccessible(true);
			return f.get(target);
		} catch (NoSuchFieldException | IllegalAccessException | RuntimeException ex) {
			return null;
		}
	}

	/** Tries a field first, then a no-arg accessor method of the same name. */
	static @Nullable Object property(@Nullable Object target, String name) {
		Object v = field(target, name);
		if (v != null) {
			return v;
		}
		return callNoArg(target, name);
	}
}
