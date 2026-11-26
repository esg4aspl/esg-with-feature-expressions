package tr.edu.iyte.esgfx.api;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.sat4j.core.VecInt;
import org.sat4j.minisat.SolverFactory;
import org.sat4j.specs.ISolver;

import tr.edu.iyte.esgfx.staticanalysis.PhiD;

/**
 * Checks that the DIMACS text an external sampler is given means the same
 * thing as the products the API generates for.
 *
 * <p>Comparing the text against a recorded file would only catch a change in
 * formatting. What matters is the set of products it admits, so this reads the
 * text back, enumerates its models over the sampling set it names, and
 * requires that set to equal the one {@link AllProductsTestGenerationAPI}
 * generates for — product by product, not merely by count.
 *
 * <p>The text is that of the feature model's CNF under the standard semantics
 * ({@link LoadedSplModel#getProductFormula()}). {@link FeatureModelCnf}, the
 * record of the engine's own clauses, is not what the API runs against.
 */
public class FeatureModelCnfCheck {

	private static final SplCase[] SPLS = new SplCase[] {
			new SplCase("SVM", "files/Cases/SodaVendingMachine/", "SVM_ESGFx.mxe"),
			new SplCase("eM", "files/Cases/eMail/", "eM_ESGFx.mxe"),
			new SplCase("El", "files/Cases/Elevator/", "El_ESGFx.mxe")
	};

	public static void main(String[] args) throws Exception {
		int pass = 0;
		int fail = 0;

		for (SplCase spl : SPLS) {
			LoadedSplModel model = SingleProductTestGenerationAPI.load(spl.caseFolder + "configs/model.xml",
					spl.caseFolder + spl.esgFxFileName);

			PhiD formula = model.getProductFormula();
			Set<String> fromCnf = enumerateDimacs(UniGenSampler.dimacsOf(formula), formula);

			Set<String> fromEngine = new LinkedHashSet<String>();
			for (SingleProductTestResult result : AllProductsTestGenerationAPI
					.generateForAllProducts(model, 1)) {
				Map<String, Boolean> concrete = new TreeMap<String, Boolean>();
				for (Map.Entry<String, Boolean> entry : result.getSelection().entrySet()) {
					Integer variable = formula.variableOf(entry.getKey());
					if (variable != null && formula.isConcrete(variable)) {
						concrete.put(entry.getKey(), entry.getValue());
					}
				}
				fromEngine.add(describe(concrete));
			}

			boolean same = fromCnf.equals(fromEngine);
			System.out.println(spl.name + ": variables " + formula.getVariableCount()
					+ " | CNF products " + fromCnf.size()
					+ " | generated products " + fromEngine.size()
					+ " | identical sets: " + same);

			if (same) {
				pass++;
			} else {
				fail++;
				Set<String> onlyCnf = new LinkedHashSet<String>(fromCnf);
				onlyCnf.removeAll(fromEngine);
				Set<String> onlyEngine = new LinkedHashSet<String>(fromEngine);
				onlyEngine.removeAll(fromCnf);
				System.out.println("  only in CNF:    " + onlyCnf);
				System.out.println("  only in engine: " + onlyEngine);
			}
		}

		System.out.println("=== Grand total: " + pass + " PASS, " + fail + " FAIL");
	}

	/** Every assignment to the text's sampling set that some model of it has, as a canonical description. */
	private static Set<String> enumerateDimacs(String dimacs, PhiD formula) throws Exception {
		ISolver solver = SolverFactory.newDefault();
		List<Integer> samplingSet = new ArrayList<Integer>();

		for (String line : dimacs.split("\n")) {
			String trimmed = line.trim();
			if (trimmed.startsWith("c ind")) {
				for (String token : trimmed.substring(5).trim().split("\\s+")) {
					if (!token.equals("0")) {
						samplingSet.add(Integer.parseInt(token));
					}
				}
				continue;
			}
			if (trimmed.startsWith("p cnf")) {
				solver.newVar(Integer.parseInt(trimmed.split("\\s+")[2]));
				continue;
			}
			if (trimmed.isEmpty() || trimmed.startsWith("c")) {
				continue;
			}
			VecInt clause = new VecInt();
			for (String token : trimmed.split("\\s+")) {
				int literal = Integer.parseInt(token);
				if (literal != 0) {
					clause.push(literal);
				}
			}
			solver.addClause(clause);
		}

		Set<String> products = new LinkedHashSet<String>();
		while (solver.isSatisfiable()) {
			int[] assignment = solver.model();
			Map<String, Boolean> concrete = new TreeMap<String, Boolean>();
			int[] sampled = new int[samplingSet.size()];
			for (int i = 0; i < sampled.length; i++) {
				int variable = samplingSet.get(i);
				sampled[i] = variable;
				for (int literal : assignment) {
					if (literal == variable) {
						sampled[i] = variable;
						concrete.put(formula.featureOf(variable), true);
					} else if (literal == -variable) {
						sampled[i] = -variable;
					}
				}
				if (!concrete.containsKey(formula.featureOf(variable))) {
					concrete.put(formula.featureOf(variable), false);
					sampled[i] = -variable;
				}
			}
			products.add(describe(concrete));
			if (SingleProductTestGenerationAPI.blockCurrentModel(solver, sampled)) {
				break;
			}
		}
		return products;
	}

	/** Selected feature names, sorted, so two selections compare by content alone. */
	private static String describe(Map<String, Boolean> selection) {
		Map<String, Boolean> sorted = new TreeMap<String, Boolean>(selection);
		List<String> enabled = new ArrayList<String>();
		for (Map.Entry<String, Boolean> entry : sorted.entrySet()) {
			if (Boolean.TRUE.equals(entry.getValue())) {
				enabled.add(entry.getKey());
			}
		}
		return enabled.toString();
	}

	private static class SplCase {
		final String name;
		final String caseFolder;
		final String esgFxFileName;

		SplCase(String name, String caseFolder, String esgFxFileName) {
			this.name = name;
			this.caseFolder = caseFolder;
			this.esgFxFileName = esgFxFileName;
		}
	}
}
