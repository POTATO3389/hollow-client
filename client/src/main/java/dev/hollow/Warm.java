package dev.hollow;

import net.minecraft.CrashReport;
import net.minecraft.SharedConstants;
import net.minecraft.client.ClientBootstrap;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;

/**
 * Called by the launcher's starter while the game waits for the Play button: the part of the start that needs neither a
 * window nor an account. The game notices later that it has been done already.
 */
public final class Warm {
	private Warm() {}

	/** The game can be played. */
	public static volatile boolean open;

	public static void prepare() throws java.io.IOException {
		SharedConstants.tryDetectVersion();
		//#if MC >= 260300
		com.mojang.blaze3d.platform.NativeLibrariesBootstrap.loadLibraries();
		// the game asks for Vulkan again when it goes on, and takes "already there" for "not there"
		org.lwjgl.vulkan.VK.destroy();
		//#endif
		var rules = DataFixers.optimize(DataFixTypes.TYPES_FOR_LEVEL_LIST);
		Bootstrap.bootStrap();
		ClientBootstrap.bootstrap();
		rules.join();
	}

	/** What the start left out, a little later and out of the way. */
	static void later() {
		open = true;
		Thread t = new Thread(() -> {
			try {
				Thread.sleep(20_000);
				CrashReport.preload();
			} catch (InterruptedException e) {
				// the game is closing
			} catch (Throwable e) {
				Hollow.LOG.warn("Crash reports will be missing some details", e);
			}
		}, "Hollow crash report preparation");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		t.start();
	}
}
