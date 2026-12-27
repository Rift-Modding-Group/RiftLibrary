package anightdazingzoroark.riftlib.util;

import anightdazingzoroark.riftlib.core.manager.AbstractAnimationData;
import org.jetbrains.annotations.NotNull;

public class MolangUtils {
	public static double booleanToDouble(boolean input) {
		return input ? 1D : 0D;
	}

	/**
	 * Parse a molang expression and get its return value
	 * */
	public static double parseValueAndGet(@NotNull AbstractAnimationData<?, ?> animationData, @NotNull String expression) {
		return animationData.evaluateExpression(expression);
	}
}
