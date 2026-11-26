package tr.edu.iyte.esgfx.api;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tr.edu.iyte.esgfx.staticanalysis.PhiD;

/**
 * Counts the products of a feature model with Ganak, an exact model counter.
 *
 * <p>A model counter computes the number of solutions without listing them,
 * so the count of a line with billions of products takes about as long as
 * that of a small one. Ganak is used, rather than a plain #SAT solver such as
 * sharpSAT, because the count wanted is a projected one: the number of
 * assignments to the concrete features that some configuration has. Counting
 * over all variables would count a product once for every way its abstract
 * features can be set.
 *
 * <p>Ganak is a native program and runs as a separate process:
 *
 * <ul>
 * <li>the command is given the path of a DIMACS file, in which a
 * {@code c p show} line names the concrete features as the projection set;
 * <li>the count is read from the {@code c s exact arb int} line of its output.
 * </ul>
 */
public final class GanakCounter implements ProductCounter {

	public static final long DEFAULT_TIMEOUT_SECONDS = 60;

	private static final Pattern COUNT_LINE = Pattern.compile("(?m)^c s exact arb int (\\d+)\\s*$");

	private final List<String> command;
	private final long timeoutSeconds;

	public GanakCounter(List<String> command) {
		this(command, DEFAULT_TIMEOUT_SECONDS);
	}

	public GanakCounter(List<String> command, long timeoutSeconds) {
		if (command == null || command.isEmpty()) {
			throw new IllegalArgumentException("A counter command is required");
		}
		this.command = new ArrayList<String>(command);
		this.timeoutSeconds = timeoutSeconds;
	}

	/** Whether the command answers, and answers correctly on a formula with three solutions. */
	public boolean isAvailable() {
		try {
			return BigInteger.valueOf(3).equals(run("p cnf 3 1\n1 2 0\nc p show 1 2 0\n"));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return false;
		} catch (Exception e) {
			return false;
		}
	}

	@Override
	public BigInteger count(LoadedSplModel model) throws Exception {
		return run(dimacsOf(model.getProductFormula()));
	}

	/** DIMACS CNF of the formula, projected onto its concrete features. */
	static String dimacsOf(PhiD formula) {
		StringBuilder text = new StringBuilder();
		text.append("p cnf ").append(formula.getVariableCount()).append(' ')
				.append(formula.getClauses().size()).append('\n');
		for (int[] clause : formula.getClauses()) {
			for (int literal : clause) {
				text.append(literal).append(' ');
			}
			text.append("0\n");
		}
		text.append("c p show");
		for (int variable : formula.getConcreteVariables()) {
			text.append(' ').append(variable);
		}
		text.append(" 0\n");
		return text.toString();
	}

	private BigInteger run(String dimacs) throws Exception {
		File input = File.createTempFile("esgfx-count", ".cnf");
		Process process = null;
		try {
			Files.write(input.toPath(), dimacs.getBytes(StandardCharsets.UTF_8));

			List<String> invocation = new ArrayList<String>(command);
			invocation.add(input.getPath());
			try {
				process = new ProcessBuilder(invocation).redirectErrorStream(true).start();
			} catch (IOException e) {
				throw new IOException("Could not start the model counter (" + command.get(0) + "): " + e.getMessage(), e);
			}
			process.getOutputStream().close();

			// Read on this thread: the output is a few kilobytes and ends when
			// the process does. The timeout is enforced by a watchdog that
			// ends the process, which also ends the read.
			final Process running = process;
			Thread watchdog = new Thread(new Runnable() {
				@Override
				public void run() {
					try {
						if (!running.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
							running.destroyForcibly();
						}
					} catch (InterruptedException e) {
						running.destroyForcibly();
					}
				}
			}, "model-counter-watchdog");
			watchdog.setDaemon(true);
			watchdog.start();

			String output;
			try (InputStream stream = process.getInputStream()) {
				output = new String(readAll(stream), StandardCharsets.UTF_8);
			} finally {
				watchdog.interrupt();
			}
			SingleProductTestGenerationAPI.stopIfInterrupted();

			int exit = process.waitFor();
			Matcher matcher = COUNT_LINE.matcher(output);
			if (exit != 0 || !matcher.find()) {
				throw new IOException("The model counter gave no count (exit " + exit + ")");
			}
			return new BigInteger(matcher.group(1));
		} finally {
			if (process != null) {
				process.destroyForcibly();
			}
			input.delete();
		}
	}

	private static byte[] readAll(InputStream stream) throws IOException {
		java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
		byte[] buffer = new byte[8192];
		int read;
		while ((read = stream.read(buffer)) != -1) {
			bytes.write(buffer, 0, read);
		}
		return bytes.toByteArray();
	}
}
