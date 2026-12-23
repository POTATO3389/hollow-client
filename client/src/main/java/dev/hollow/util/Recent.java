package dev.hollow.util;

import com.mojang.blaze3d.platform.NativeImage;
import dev.hollow.Hollow;
import dev.hollow.compat.Mc;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.world.level.storage.LevelSummary;
import org.jspecify.annotations.Nullable;

/** What the player did last, to jump right back in. */
public final class Recent {
	private Recent() {}

	public static @Nullable LevelSummary world;
	public static @Nullable ServerData server;
	public static @Nullable FaviconTexture worldIcon, serverIcon;

	public static void refresh() {
		var mc = Mc.mc();
		server = null;
		String ip = mc.options.lastMpIp;
		if (ip != null && !ip.isBlank()) {
			ServerList l = new ServerList(mc);
			l.load();
			server = l.get(ip);
			if (server == null) server = new ServerData(ip, ip, ServerData.Type.OTHER);
			serverIcon = icon(serverIcon, FaviconTexture.forServer(mc.getTextureManager(), ip), server.getIconBytes());
		}
		try {
			mc.getLevelSource().loadLevelSummaries(mc.getLevelSource().findLevelCandidates()).thenAcceptAsync(Recent::pick, mc).exceptionally(e -> null);
		} catch (Exception e) {
			Hollow.LOG.debug("No worlds to look through", e);
		}
	}

	private static void pick(List<LevelSummary> all) {
		LevelSummary best = null;
		for (LevelSummary s : all) if (s.primaryActionActive() && !s.isLocked() && (best == null || s.getLastPlayed() > best.getLastPlayed())) best = s;
		world = best;
		if (best == null) return;
		byte[] b = null;
		try {
			Path p = best.getIcon();
			if (p != null && Files.isRegularFile(p)) b = Files.readAllBytes(p);
		} catch (Exception e) {
			Hollow.LOG.debug("World without a readable picture", e);
		}
		worldIcon = icon(worldIcon, FaviconTexture.forWorld(Mc.mc().getTextureManager(), best.getLevelId()), b);
	}

	private static @Nullable FaviconTexture icon(@Nullable FaviconTexture old, FaviconTexture now, byte @Nullable [] png) {
		if (old != null && !old.isClosed()) old.close();
		if (png == null) { now.close(); return null; }
		try {
			now.upload(NativeImage.read(png));
			return now;
		} catch (Exception e) {
			now.close();
			return null;
		}
	}

	public static String ago(long millis) {
		long s = Math.max(0, System.currentTimeMillis() - millis) / 1000;
		if (s < 90) return "just now";
		if (s < 3600) return s / 60 + " min ago";
		if (s < 86400) return s / 3600 + " h ago";
		if (s < 172800) return "yesterday";
		if (s < 86400 * 60) return s / 86400 + " days ago";
		return s / (86400 * 30) + " months ago";
	}
}
