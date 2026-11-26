package tr.edu.iyte.esgfx.api;

import java.math.BigInteger;

/**
 * Says how many products a feature model has.
 *
 * <p>Kept as an interface because there are two ways to know: walk the
 * products one by one, which needs nothing but the SAT solver and takes as
 * long as there are products, or ask a model counter, which does not list
 * them and answers at once on lines far too large to walk.
 */
public interface ProductCounter {

	BigInteger count(LoadedSplModel model) throws Exception;

	/** Counts by walking the enumeration; always available. */
	ProductCounter BY_ENUMERATION = new ProductCounter() {
		@Override
		public BigInteger count(LoadedSplModel model) throws Exception {
			return BigInteger.valueOf(SingleProductTestGenerationAPI.countValidConfigurations(model));
		}
	};
}
