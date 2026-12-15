package link.infra.mixintrace.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.CrashReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Builds a crash report on the client thread and checks that MixinTrace adds its
 * "Mixins in Stacktrace" lists to both the head stack trace and the category stack trace.
 */
public class MixinTraceClientTest implements FabricClientGameTest {
	private static final Logger LOGGER = LoggerFactory.getLogger("mixintrace-gametest");
	private static final String HEADER = "Mixins in Stacktrace:";

	@Override
	public void runTest(ClientGameTestContext context) {
		String details = context.computeOnClient(client -> buildReport());
		LOGGER.info("Crash report details built by the gametest:\n{}", details);

		int headIndex = details.indexOf("-- Head --");
		int categoryIndex = details.indexOf("-- MixinTrace test category --");
		check(headIndex >= 0, "the report has a head section");
		check(categoryIndex > headIndex, "the report has the test category after the head");

		String head = details.substring(headIndex, categoryIndex);
		String category = details.substring(categoryIndex);

		// The head trace only holds the test's own throwing method, which no mixin targets.
		check(head.contains(HEADER + " None found"), "the head section lists its mixins (none expected)");
		check(head.indexOf(HEADER) == head.lastIndexOf(HEADER), "the head section lists its mixins only once");

		// The category trace runs through the client main loop. Fabric API mixes into
		// net.minecraft.client.Minecraft, so MixinTrace must name it with at least one mixin and its config.
		check(category.contains(HEADER), "the category section lists its mixins");
		int minecraftIndex = category.indexOf("\n\tnet.minecraft.client.Minecraft:\n\t\t");
		check(minecraftIndex >= 0, "the category section names net.minecraft.client.Minecraft and its mixins");
		String firstMixinLine = category.substring(minecraftIndex).split("\n")[2];
		check(firstMixinLine.matches("\t\t\\S+ \\(\\S+\\.json\\)"), "each mixin line has the mixin class and its config file: " + firstMixinLine);

		// A report with no categories has no head section, so nothing is written before the hook runs.
		String empty = context.computeOnClient(client -> {
			StringBuilder builder = new StringBuilder();
			CrashReport.forThrowable(new RuntimeException("MixinTrace gametest exception"), "MixinTrace gametest").getDetails(builder);
			return builder.toString();
		});
		LOGGER.info("Details of a report with no categories:\n{}", empty);
		check(!empty.contains("-- Head --"), "a report with no categories has no head section, and getDetails does not throw");
	}

	private static String buildReport() {
		RuntimeException exception;
		try {
			throwTestException();
			throw new AssertionError("unreachable");
		} catch (RuntimeException e) {
			exception = e;
		}

		CrashReport report = CrashReport.forThrowable(exception, "MixinTrace gametest");
		report.addCategory("MixinTrace test category");
		return report.getDetails();
	}

	private static void throwTestException() {
		throw new RuntimeException("MixinTrace gametest exception");
	}

	private static void check(boolean condition, String what) {
		if (!condition) {
			throw new AssertionError("Check failed: " + what);
		}
		LOGGER.info("ok: {}", what);
	}
}
