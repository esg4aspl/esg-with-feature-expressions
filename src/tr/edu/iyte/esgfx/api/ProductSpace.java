package tr.edu.iyte.esgfx.api;

import java.util.LinkedHashMap;
import java.util.Map;

import org.sat4j.core.VecInt;
import org.sat4j.minisat.SolverFactory;
import org.sat4j.specs.ContradictionException;
import org.sat4j.specs.ISolver;

import tr.edu.iyte.esgfx.staticanalysis.PhiD;

/**
 * The products of a loaded model, as the generation API understands them.
 *
 * <p>What is valid is decided by the feature model's CNF under the standard
 * semantics ({@link LoadedSplModel#getProductFormula()}), not by the clauses of
 * {@code SATSolverGenerationFromFeatureModel}, which leave out valid
 * configurations and admit invalid ones.
 *
 * <p>A product is an assignment to the concrete features. Two configurations
 * that differ only in an abstract feature are the same product: they give the
 * same product-level model and the same tests. So products are counted and
 * enumerated once each, and a selection is valid when some configuration
 * agrees with it on the concrete features.
 *
 * <p>A selection, here and in the rest of the API, maps every feature that has
 * a feature expression to its truth value. The few abstract features among
 * them (the parents of groups, a root that labels an event) take their value
 * from a configuration of the product.
 */
final class ProductSpace {

	/** Receives each product in enumeration order, numbered from 1. */
	interface Visitor {
		/** @return false to end the enumeration here */
		boolean visit(int productId, Map<String, Boolean> selection) throws Exception;
	}

	private ProductSpace() {
	}

	/** The number of products, or {@code cap} once that many have been seen. */
	static long count(LoadedSplModel model, final long cap) throws Exception {
		final long[] count = { 0 };
		if (cap > 0) {
			walk(model.getProductFormula(), new ModelVisitor() {
				@Override
				public boolean visit(int[] solverModel) {
					count[0]++;
					return count[0] < cap;
				}
			});
		}
		return count[0];
	}

	/** Walks the products in the order every caller sees them in. */
	static void forEach(final LoadedSplModel model, final Visitor visitor) throws Exception {
		final PhiD formula = model.getProductFormula();
		final int[] productId = { 0 };
		walk(formula, new ModelVisitor() {
			@Override
			public boolean visit(int[] solverModel) throws Exception {
				productId[0]++;
				return visitor.visit(productId[0], selectionOf(model, formula, solverModel));
			}
		});
	}

	/** Receives a configuration of each product, every variable assigned. */
	private interface ModelVisitor {
		/** @return false to end the walk here */
		boolean visit(int[] solverModel) throws Exception;
	}

	/**
	 * The enumeration itself: solve, hand the model over, exclude every
	 * configuration that agrees with it on the concrete features, repeat. Each
	 * product is visited once.
	 *
	 * <p>How the solver is driven decides whether a large line can be walked at
	 * all. On Tesla's 428,544 products, sat4j's default solver asked afresh for
	 * each product slows down as the blocking clauses pile up and does not
	 * finish in ten minutes; the light solver, kept in one continuing search and
	 * given each exclusion as a blocking clause, takes under a minute.
	 */
	private static void walk(PhiD formula, ModelVisitor visitor) throws Exception {
		ISolver solver = solverFor(formula);
		if (solver == null) {
			return;
		}
		int[] concrete = formula.getConcreteVariables();
		try {
			while (solver.isSatisfiable(true)) {
				SingleProductTestGenerationAPI.stopIfInterrupted();
				int[] solverModel = allVariables(solver.model(), formula.getVariableCount());
				if (!visitor.visit(solverModel) || concrete.length == 0) {
					return;
				}
				VecInt blocking = new VecInt(concrete.length);
				for (int variable : concrete) {
					blocking.push(-solverModel[variable - 1]);
				}
				try {
					solver.addBlockingClause(blocking);
				} catch (ContradictionException exhausted) {
					// The solver refuses the clause once no other product is left.
					return;
				}
			}
		} finally {
			SingleProductTestGenerationAPI.releaseSolver(solver);
		}
	}

	/**
	 * A solver holding the formula, or null when the formula is contradictory
	 * on its face. Its timeout is counted in conflicts rather than seconds: a
	 * timeout in seconds has sat4j keep a timer thread per search, and the limit
	 * is never meant to be reached here, since what bounds a walk is the caller
	 * interrupting it.
	 */
	private static ISolver solverFor(PhiD formula) {
		ISolver solver = SolverFactory.newLight();
		solver.setTimeoutOnConflicts(Integer.MAX_VALUE);
		solver.newVar(formula.getVariableCount());
		try {
			for (int[] clause : formula.getClauses()) {
				solver.addClause(new VecInt(clause));
			}
		} catch (ContradictionException contradictory) {
			return null;
		}
		return solver;
	}

	/**
	 * The solver model over variables 1..n, in order. sat4j leaves out a
	 * variable that occurs in no clause; it is unconstrained, and is read as not
	 * selected.
	 */
	private static int[] allVariables(int[] model, int variables) {
		int[] full = new int[variables];
		for (int variable = 1; variable <= variables; variable++) {
			full[variable - 1] = -variable;
		}
		for (int literal : model) {
			full[Math.abs(literal) - 1] = literal;
		}
		return full;
	}

	/**
	 * The selection of the product that agrees with the given one on the
	 * concrete features, or null when there is none, which is to say when the
	 * given selection is not valid. A feature the selection does not mention is
	 * taken as not selected.
	 */
	static Map<String, Boolean> complete(LoadedSplModel model, Map<String, Boolean> selection) throws Exception {
		PhiD formula = model.getProductFormula();
		ISolver solver = solverFor(formula);
		if (solver == null) {
			return null;
		}
		try {
			int[] concrete = formula.getConcreteVariables();
			VecInt assumptions = new VecInt(concrete.length);
			for (int variable : concrete) {
				boolean selected = Boolean.TRUE.equals(selection.get(formula.featureOf(variable)));
				assumptions.push(selected ? variable : -variable);
			}
			if (!solver.isSatisfiable(assumptions)) {
				return null;
			}
			int[] solverModel = allVariables(solver.model(), formula.getVariableCount());
			Map<String, Boolean> completed = selectionOf(model, formula, solverModel);
			// A feature expression over a name the feature model does not have
			// keeps the value it was given.
			for (Map.Entry<String, Boolean> entry : selection.entrySet()) {
				if (completed.containsKey(entry.getKey()) && formula.variableOf(entry.getKey()) == null) {
					completed.put(entry.getKey(), Boolean.TRUE.equals(entry.getValue()));
				}
			}
			return completed;
		} finally {
			SingleProductTestGenerationAPI.releaseSolver(solver);
		}
	}

	/** Reads a configuration of the formula as a selection. */
	private static Map<String, Boolean> selectionOf(LoadedSplModel model, PhiD formula, int[] solverModel) {
		Map<String, Boolean> selection = new LinkedHashMap<String, Boolean>();
		for (String featureName : model.getFeatureExpressionMap().keySet()) {
			if (featureName.contains("!")) {
				continue;
			}
			Integer variable = formula.variableOf(featureName);
			selection.put(featureName, variable != null && solverModel[variable - 1] > 0);
		}
		return selection;
	}
}
