package tr.edu.iyte.esgfx.api;

import java.util.Map;

import tr.edu.iyte.esg.model.ESG;
import tr.edu.iyte.esgfx.model.featureexpression.FeatureExpression;
import tr.edu.iyte.esgfx.model.featuremodel.FeatureModel;
import tr.edu.iyte.esgfx.staticanalysis.PhiD;

public final class LoadedSplModel {

	private final FeatureModel featureModel;
	private final ESG esgFx;
	private final Map<String, FeatureExpression> featureExpressionMap;
	private final PhiD productFormula;

	public LoadedSplModel(FeatureModel featureModel, ESG esgFx,
			Map<String, FeatureExpression> featureExpressionMap) {
		this(featureModel, esgFx, featureExpressionMap, null);
	}

	/**
	 * @param productFormula the feature model's CNF under the standard
	 *        semantics, with its abstract features marked; it decides which
	 *        configurations are valid and which of them are the same product
	 */
	public LoadedSplModel(FeatureModel featureModel, ESG esgFx,
			Map<String, FeatureExpression> featureExpressionMap, PhiD productFormula) {
		this.featureModel = featureModel;
		this.esgFx = esgFx;
		this.featureExpressionMap = featureExpressionMap;
		this.productFormula = productFormula;
	}

	public FeatureModel getFeatureModel() {
		return featureModel;
	}

	public ESG getEsgFx() {
		return esgFx;
	}

	public Map<String, FeatureExpression> getFeatureExpressionMap() {
		return featureExpressionMap;
	}

	/**
	 * The feature model's CNF under the standard semantics. Present on every
	 * model that {@link SingleProductTestGenerationAPI#load} returns.
	 *
	 * @throws IllegalStateException for a model built without one
	 */
	public PhiD getProductFormula() {
		if (productFormula == null) {
			throw new IllegalStateException(
					"This model was built without its feature model formula; load it with SingleProductTestGenerationAPI.load");
		}
		return productFormula;
	}
}
