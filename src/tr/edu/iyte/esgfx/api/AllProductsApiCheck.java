package tr.edu.iyte.esgfx.api;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Replays {@link AllProductsTestGenerationAPI} against the per-product test
 * sequences the RQ1 pipelines recorded.
 *
 * <p>A product is matched to its record by its configuration, not by its
 * number: the pipelines numbered the products in the order the engine's own
 * clauses enumerated them, and the API enumerates the feature model's CNF
 * under the standard semantics. Every recorded product has to be reached and
 * has to get the recorded suite. A product the pipelines never recorded (the
 * engine's clauses left out the configurations without an optional feature) is
 * reported as NEW and has nothing to be compared with.
 */
public class AllProductsApiCheck {

	private static final Pattern SUFFIX_PATTERN = Pattern.compile("_\\d+");
	private static final Pattern COVERAGE_PATTERN = Pattern.compile("L\\d\\s+is\\s+([0-9]+(?:\\.[0-9]+)?)%");
	private static final Pattern CONFIGURATION_PATTERN = Pattern.compile("^(P\\d+): <(.*)>:\\d+ features$");

	private static final SplCase[] SPLS = new SplCase[] {
			new SplCase("SVM", "files/Cases/SodaVendingMachine/", "SVM_ESGFx.mxe"),
			new SplCase("eM", "files/Cases/eMail/", "eM_ESGFx.mxe"),
			new SplCase("El", "files/Cases/Elevator/", "El_ESGFx.mxe")
	};

	public static void main(String[] args) throws Exception {
		int grandPass = 0;
		int grandFail = 0;

		for (SplCase spl : SPLS) {
			LoadedSplModel model = SingleProductTestGenerationAPI.load(spl.caseFolder + "configs/model.xml",
					spl.caseFolder + spl.esgFxFileName);

			Map<Set<String>, String> recordedNames = readRecordedConfigurations(
					new File(spl.caseFolder + spl.name + "_ProductConfigurations.txt"));

			for (int coverageLength = 1; coverageLength <= 4; coverageLength++) {
				List<SingleProductTestResult> results = AllProductsTestGenerationAPI.generateForAllProducts(model,
						coverageLength);

				int passCount = 0;
				int failCount = 0;
				int newCount = 0;
				Set<String> reached = new TreeSet<String>();

				for (SingleProductTestResult result : results) {
					Set<String> selected = new TreeSet<String>();
					for (Map.Entry<String, Boolean> entry : result.getSelection().entrySet()) {
						if (entry.getValue()) {
							selected.add(entry.getKey());
						}
					}
					String productName = recordedNames.get(selected);
					if (productName == null) {
						System.out.println("NEW " + spl.name + " L" + coverageLength + " : " + selected
								+ " has no recorded product");
						newCount++;
						continue;
					}
					if (!reached.add(productName)) {
						System.out.println("FAIL " + spl.name + " " + productName + " L" + coverageLength
								+ " : generated twice");
						failCount++;
						continue;
					}
					File groundTruthFile = new File(spl.caseFolder + "testsequences/L" + coverageLength + "/"
							+ productName + "_L" + coverageLength + ".txt");

					if (!groundTruthFile.exists()) {
						System.out.println("MISSING " + spl.name + " " + productName + " L" + coverageLength);
						failCount++;
						continue;
					}

					GroundTruth groundTruth = parseGroundTruth(groundTruthFile);
					int groundTruthEvents = 0;
					for (List<String> sequence : groundTruth.sequences) {
						groundTruthEvents += sequence.size();
					}

					boolean matches = Math.abs(result.getCoveragePercentage() - groundTruth.coverage) < 0.01
							&& result.getSequenceCount() == groundTruth.sequences.size()
							&& result.getTotalEventCount() == groundTruthEvents
							&& buildMultiset(result.getTestSequencesAsEventNames())
									.equals(buildMultiset(groundTruth.sequences));

					if (matches) {
						passCount++;
					} else {
						System.out.println("FAIL " + spl.name + " " + productName + " L" + coverageLength
								+ " : coverage " + result.getCoveragePercentage() + " vs " + groundTruth.coverage
								+ "; seqCount " + result.getSequenceCount() + " vs " + groundTruth.sequences.size()
								+ "; totalEvents " + result.getTotalEventCount() + " vs " + groundTruthEvents);
						failCount++;
					}
				}

				for (String recordedName : recordedNames.values()) {
					if (!reached.contains(recordedName)) {
						System.out.println("FAIL " + spl.name + " " + recordedName + " L" + coverageLength
								+ " : recorded product was not generated");
						failCount++;
					}
				}

				System.out.println("--- " + spl.name + " L" + coverageLength + " summary: " + results.size()
						+ " products, " + passCount + " PASS, " + failCount + " FAIL, " + newCount + " NEW");
				grandPass += passCount;
				grandFail += failCount;
			}
		}

		System.out.println("=== Grand total across all SPLs: " + grandPass + " PASS, " + grandFail + " FAIL");
	}

	/** Lines of the form {@code P0001: <e, au>:2 features}: the selected features of each recorded product. */
	private static Map<Set<String>, String> readRecordedConfigurations(File file) throws Exception {
		Map<Set<String>, String> names = new LinkedHashMap<Set<String>, String>();
		try (BufferedReader br = new BufferedReader(new FileReader(file))) {
			String line;
			while ((line = br.readLine()) != null) {
				Matcher matcher = CONFIGURATION_PATTERN.matcher(line.trim());
				if (!matcher.matches()) {
					continue;
				}
				Set<String> selected = new TreeSet<String>();
				for (String feature : matcher.group(2).split(",\\s*")) {
					if (!feature.trim().isEmpty()) {
						selected.add(feature.trim());
					}
				}
				if (names.put(selected, matcher.group(1)) != null) {
					throw new IllegalStateException(file + " records the configuration " + selected + " twice");
				}
			}
		}
		return names;
	}

	private static Map<String, Integer> buildMultiset(List<List<String>> sequences) {
		Map<String, Integer> multiset = new LinkedHashMap<String, Integer>();
		for (List<String> sequence : sequences) {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < sequence.size(); i++) {
				if (i > 0) {
					sb.append(",");
				}
				sb.append(SUFFIX_PATTERN.matcher(sequence.get(i)).replaceAll(""));
			}
			multiset.merge(sb.toString(), 1, Integer::sum);
		}
		return multiset;
	}

	private static GroundTruth parseGroundTruth(File file) throws Exception {
		GroundTruth groundTruth = new GroundTruth();
		try (BufferedReader br = new BufferedReader(new FileReader(file))) {
			String line;
			while ((line = br.readLine()) != null) {
				if (line.isEmpty()) {
					continue;
				}
				Matcher coverageMatcher = COVERAGE_PATTERN.matcher(line);
				if (coverageMatcher.find()) {
					groundTruth.coverage = Double.parseDouble(coverageMatcher.group(1));
					continue;
				}
				int colon = line.indexOf(" : ");
				if (colon < 0) {
					continue;
				}
				String tail = line.substring(colon + 3).trim();
				List<String> sequence = new ArrayList<String>();
				if (!tail.isEmpty()) {
					for (String token : tail.split(",\\s*")) {
						sequence.add(token.trim());
					}
				}
				groundTruth.sequences.add(sequence);
			}
		}
		return groundTruth;
	}

	private static class GroundTruth {
		final List<List<String>> sequences = new ArrayList<List<String>>();
		double coverage;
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
