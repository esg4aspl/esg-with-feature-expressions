package tr.edu.iyte.esgfx.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Generates tests for every product of a feature model. The products come
 * from {@link ProductSpace}; the generation itself is delegated to
 * {@link SingleProductTestGenerationAPI} so both entry points run the same
 * pipeline.
 */
public final class AllProductsTestGenerationAPI {

	private AllProductsTestGenerationAPI() {
	}

	public static List<SingleProductTestResult> generateForAllProducts(final LoadedSplModel model,
			final int coverageLength) throws Exception {

		synchronized (model) {
			final List<SingleProductTestResult> results = new ArrayList<SingleProductTestResult>();

			// Product IDs are positions in the enumeration, the numbering the
			// enumeration sampler reports its draws under.
			ProductSpace.forEach(model, new ProductSpace.Visitor() {
				@Override
				public boolean visit(int productId, Map<String, Boolean> selection) throws Exception {
					results.add(SingleProductTestGenerationAPI.generateForProduct(model, productId, selection,
							coverageLength));
					return true;
				}
			});

			return results;
		}
	}
}
