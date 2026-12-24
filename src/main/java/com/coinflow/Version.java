package com.coinflow;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

/**
 * Accessor for the Coin Flow plugin version. Dev/test builds read
 * {@code runelite-plugin.properties} off the classpath (copied in by
 * {@code processResources}); shipped jars get it from
 * {@code runelite_plugin.json}, the descriptor the hub injects into every
 * packaged plugin. The hardcoded constant is a last-resort fallback for
 * environments where neither resource is present.
 */
@Slf4j
public class Version
{
	private static final String FALLBACK_VERSION = "1.18.0";
	private static final Pattern HUB_VERSION_FIELD = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"");
	private static final String VERSION = loadVersion();

	private Version()
	{
	}

	private static String loadVersion()
	{
		String version = readPropertiesVersion();
		if (version == null)
		{
			version = readHubManifestVersion();
		}
		return version != null ? version : FALLBACK_VERSION;
	}

	private static String readPropertiesVersion()
	{
		try (InputStream in = Version.class.getResourceAsStream("/runelite-plugin.properties"))
		{
			if (in != null)
			{
				Properties props = new Properties();
				props.load(in);
				String version = props.getProperty("version");
				if (version != null && !version.trim().isEmpty())
				{
					return version.trim();
				}
			}
		}
		catch (Exception e)
		{
			log.debug("Could not read runelite-plugin.properties; trying runelite_plugin.json", e);
		}
		return null;
	}

	/**
	 * Reads {@code version} out of {@code /runelite_plugin.json}, which the
	 * plugin hub generates from the root properties file and embeds in the
	 * shipped jar. Flat hub-controlled JSON — a field match is sufficient
	 * (a static class cannot use the injected Gson anyway).
	 */
	private static String readHubManifestVersion()
	{
		try (InputStream in = Version.class.getResourceAsStream("/runelite_plugin.json"))
		{
			if (in != null)
			{
				String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
				Matcher m = HUB_VERSION_FIELD.matcher(json);
				if (m.find() && !m.group(1).trim().isEmpty())
				{
					return m.group(1).trim();
				}
			}
		}
		catch (Exception e)
		{
			log.debug("Could not read runelite_plugin.json; using fallback version", e);
		}
		return null;
	}

	/**
	 * Returns the semantic version string (e.g., "1.0.0").
	 */
	public static String getVersion()
	{
		return VERSION;
	}

	/**
	 * Returns the prefixed version string (e.g., "v1.0.0").
	 */
	public static String getFormattedVersion()
	{
		return "v" + VERSION;
	}

	/**
	 * Dot-separated numeric version compare ("1.14.0" vs "1.9.2"). Missing
	 * trailing segments read as 0 and non-numeric suffixes are ignored, so
	 * "1.14.1" &gt; "1.14" and "1.14.0-SNAPSHOT" == "1.14.0". Null reads as
	 * "0". Returns negative, zero, or positive like a Comparator.
	 */
	public static int compare(String a, String b)
	{
		String[] pa = (a == null ? "0" : a).split("\\.");
		String[] pb = (b == null ? "0" : b).split("\\.");
		int n = Math.max(pa.length, pb.length);
		for (int i = 0; i < n; i++)
		{
			int x = i < pa.length ? numericPrefix(pa[i]) : 0;
			int y = i < pb.length ? numericPrefix(pb[i]) : 0;
			if (x != y)
			{
				return Integer.compare(x, y);
			}
		}
		return 0;
	}

	private static int numericPrefix(String segment)
	{
		int value = 0;
		for (int i = 0; i < segment.length(); i++)
		{
			char c = segment.charAt(i);
			if (!Character.isDigit(c))
			{
				break;
			}
			value = value * 10 + (c - '0');
		}
		return value;
	}
}
