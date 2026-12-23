package dev.hollow.boot;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** How arguments travel between the launcher and the starter: one on each line, an empty line at the end. */
final class Words {
	private Words() {}

	static BufferedReader open(File f) throws IOException {
		return new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8));
	}

	/** Nothing at all when the end is missing. */
	static String[] read(BufferedReader r) throws IOException {
		List<String> out = new ArrayList<String>();
		for (String l; (l = r.readLine()) != null;) {
			if (l.isEmpty()) return out.toArray(new String[0]);
			out.add(unescape(l));
		}
		return new String[0];
	}

	/** Every line starts with a dot, so that empty arguments survive; line breaks are written as \n. */
	static String escape(String a) {
		return "." + a.replace("\\", "\\\\").replace("\n", "\\n");
	}

	/** In one go: a folder of Windows can be called \newest, and that is no line break. */
	static String unescape(String l) {
		StringBuilder s = new StringBuilder(l.length());
		for (int i = 1; i < l.length(); i++) {
			char c = l.charAt(i);
			if (c == '\\' && i + 1 < l.length()) {
				c = l.charAt(++i);
				if (c == 'n') c = '\n';
			}
			s.append(c);
		}
		return s.toString();
	}

	/** Adds the note with the server or world somebody has clicked on in Hollow. It counts once, and only for a few minutes. */
	static String[] join(String[] args, File note) {
		if (!note.isFile()) return args;
		boolean fresh = Math.abs(System.currentTimeMillis() - note.lastModified()) < 15 * 60000L;
		try {
			BufferedReader r = open(note);
			String[] more;
			try {
				more = read(r);
			} finally {
				r.close();
			}
			note.delete();
			if (!fresh || more.length == 0) return args;
			String[] all = Arrays.copyOf(args, args.length + more.length);
			System.arraycopy(more, 0, all, args.length, more.length);
			return all;
		} catch (IOException e) {
			return args;
		}
	}
}
