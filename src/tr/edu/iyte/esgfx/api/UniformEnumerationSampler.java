package tr.edu.iyte.esgfx.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Draws a uniform random sample by picking positions in the enumeration of
 * the products and then walking that enumeration to collect them — the method
 * the research pipelines use.
 *
 * <p>Uniform over the products, and reproducible for a given seed. The
 * cost is that it walks the enumeration, so it suits models that can be
 * enumerated at all; past that point a sampler that does not enumerate is
 * needed.
 */
public final class UniformEnumerationSampler implements ProductConfigurationSampler {

	private final ProductCounter counter;

	/** Counts the products by walking them, which doubles the walking. */
	public UniformEnumerationSampler() {
		this(ProductCounter.BY_ENUMERATION);
	}

	/**
	 * @param counter says how many products there are. The draw depends on that
	 *        number alone, so any exact counter gives the same sample; one that
	 *        does not walk the products saves the first of the two walks.
	 */
	public UniformEnumerationSampler(ProductCounter counter) {
		this.counter = counter;
	}

	@Override
	public List<SampledConfiguration> sample(LoadedSplModel model, int sampleSize, long seed) throws Exception {
		if (sampleSize < 1) {
			throw new IllegalArgumentException("sampleSize must be at least 1, got " + sampleSize);
		}

		synchronized (model) {
			// The draw is over positions, so the number of products has to be
			// known before any position can be chosen.
			// A count past what a long holds is past what can be walked anyway.
			long validCount = counter.count(model).min(java.math.BigInteger.valueOf(Long.MAX_VALUE)).longValue();
			if (validCount == 0) {
				return new ArrayList<SampledConfiguration>();
			}

			int drawCount = (int) Math.min(sampleSize, validCount);
			Set<Integer> positions = new LinkedHashSet<Integer>();
			Random random = new Random(seed);
			while (positions.size() < drawCount) {
				positions.add(random.nextInt((int) Math.min(validCount, Integer.MAX_VALUE)) + 1);
			}

			List<Integer> targets = new ArrayList<Integer>(positions);
			Collections.sort(targets);

			return collect(model, targets);
		}
	}

	/** Walks the enumeration once, keeping the products at the target positions. */
	private List<SampledConfiguration> collect(LoadedSplModel model, final List<Integer> targets) throws Exception {
		final List<SampledConfiguration> sampled = new ArrayList<SampledConfiguration>(targets.size());

		ProductSpace.forEach(model, new ProductSpace.Visitor() {
			@Override
			public boolean visit(int productId, Map<String, Boolean> selection) {
				if (productId == targets.get(sampled.size())) {
					sampled.add(new SampledConfiguration(productId, selection));
				}
				// Nothing past the last target is needed.
				return sampled.size() < targets.size();
			}
		});

		return sampled;
	}
}
