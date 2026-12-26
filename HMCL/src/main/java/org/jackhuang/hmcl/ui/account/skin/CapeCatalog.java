/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2026 huangyuhui <huanghongxun2008@126.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.jackhuang.hmcl.ui.account.skin;

import org.jackhuang.hmcl.util.i18n.I18n;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;

/// Resolves Minecraft cape aliases into display names and bundled textures.
///
/// The Minecraft profile API identifies capes by a free-form alias. This
/// catalog maps the official aliases (plus display-name synonyms and the
/// historical `Cherry Blossom Cape` alias) through a compact, punctuation-free
/// lookup key. Unknown aliases fall back to their cleaned raw text, and no
/// alias is ever used as a file system path.
@NotNullByDefault
public final class CapeCatalog {
    /// Classpath prefix of bundled cape preview textures.
    private static final String RESOURCE_PREFIX = "/assets/img/capes/";

    /// Matches MINECON aliases and extracts their year for the subtitle.
    private static final Pattern MINECON_PATTERN = Pattern.compile(
            "(?i)\\b(?:minecon|minecraft\\s+live|minecraft\\s+festival)\\s*(20\\d{2})\\b"
    );

    /// Compact alias lookup built from the official alias table and synonyms.
    private static final @Unmodifiable Map<String, String> COMPACT_INDEX = buildIndex();

    /// Maximum display length for an unknown alias.
    private static final int MAX_RAW_ALIAS_LENGTH = 64;

    /// Prevents instantiation of this catalog.
    private CapeCatalog() {
    }

    /// A resolved cape label and optional bundled preview resource.
    ///
    /// @param key          the canonical translation key suffix
    /// @param resourcePath the bundled classpath resource, or `null` when the
    ///                     texture must be fetched from the profile URL
    /// @param name         the display name
    /// @param description  the secondary description
    public record CapeInfo(
            String key,
            @Nullable String resourcePath,
            String name,
            String description
    ) {
    }

    /// Resolves an alias returned by the Minecraft profile API.
    ///
    /// @param alias the cape alias, possibly `null` or blank
    /// @return localized display text and the bundled resource path if present
    public static CapeInfo resolve(@Nullable String alias) {
        String raw = cleanDisplayAlias(alias);
        if (raw.isEmpty()) {
            return new CapeInfo("", null, i18n("account.skin.cape.unknown"), i18n("account.skin.cape.description"));
        }

        String key = findKey(raw);
        return new CapeInfo(
                key,
                resolveResource(key),
                resolveName(raw, key),
                resolveDescription(raw)
        );
    }

    /// Resolves a cape display name without touching the filesystem.
    ///
    /// @param alias the raw alias from the profile API
    /// @return the localized display name, or the cleaned alias itself
    public static String displayName(@Nullable String alias) {
        return resolve(alias).name();
    }

    /// Converts an alias to the compact lookup form.
    ///
    /// The conversion applies Unicode NFKC normalization, lower-cases with the
    /// root locale, and removes everything except ASCII letters and digits.
    ///
    /// @param alias the raw alias, possibly `null`
    /// @return the compact lower-case key, or an empty string
    public static String compact(@Nullable String alias) {
        if (alias == null) {
            return "";
        }
        return Normalizer.normalize(alias, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }

    /// Finds the canonical key suffix for an alias.
    ///
    /// @param alias the non-blank raw alias
    /// @return the canonical key suffix, or an empty string when unknown
    static String findKey(String alias) {
        String compact = compact(alias);
        String key = COMPACT_INDEX.get(compact);
        if (key != null) {
            return key;
        }

        // Some clients and older API samples append " Cape" to the alias.
        if (compact.length() > 4 && compact.endsWith("cape")) {
            key = COMPACT_INDEX.get(compact.substring(0, compact.length() - 4));
            if (key != null) {
                return key;
            }
        }

        // Fall back to a slug for aliases that gain a translation or bundled
        // resource in the future without requiring a catalog update.
        String slug = slugify(alias);
        if (!slug.isEmpty() && (hasTranslation(slug) || hasBundledTexture(slug))) {
            return slug;
        }
        return slug;
    }

    /// Builds the immutable compact-alias index.
    ///
    /// @return the compact key to canonical suffix map
    private static @Unmodifiable Map<String, String> buildIndex() {
        Map<String, String> index = new HashMap<>();

        // Official Java profile API aliases.
        putAlias(index, "15th Anniversary", "15th_anniversary");
        putAlias(index, "Birthday", "birthday");
        putAlias(index, "cheapsh0t", "cheapsh0t");
        putAlias(index, "Cherry Blossom", "cherry_blossom");
        putAlias(index, "Cobalt", "cobalt");
        putAlias(index, "dannyBstyle", "dannybstyle");
        putAlias(index, "Follower's", "follower_s");
        putAlias(index, "Home", "home");
        putAlias(index, "JulianClark", "julianclark");
        putAlias(index, "MapMaker", "mapmaker");
        putAlias(index, "MCC 15th Year", "mcc_15th_year");
        putAlias(index, "Menace", "menace");
        putAlias(index, "Migrator", "migrator");
        putAlias(index, "MillionthSale", "millionthsale");
        putAlias(index, "Minecon2011", "minecon2011");
        putAlias(index, "Minecon2012", "minecon2012");
        putAlias(index, "Minecon2013", "minecon2013");
        putAlias(index, "Minecon2015", "minecon2015");
        putAlias(index, "Minecon2016", "minecon2016");
        putAlias(index, "Minecraft Experience", "minecraft_experience");
        putAlias(index, "Moderator", "moderator");
        putAlias(index, "Mojang-new", "mojang_new");
        putAlias(index, "Mojang Office", "mojang_office");
        putAlias(index, "Mojang-old", "mojang_old");
        putAlias(index, "Mojang", "mojang");
        putAlias(index, "MrMessiah", "mrmessiah");
        putAlias(index, "Prismarine", "prismarine");
        putAlias(index, "Purple Heart", "purple_heart");
        putAlias(index, "ScrollsChamp", "scrollschamp");
        putAlias(index, "Translator-chinese", "translator_chinese");
        putAlias(index, "Translator", "translator");
        putAlias(index, "Turtle", "turtle");
        putAlias(index, "Valentine", "valentine");
        putAlias(index, "Vanilla", "vanilla");
        putAlias(index, "Yearn", "yearn");
        putAlias(index, "Pan", "pan");
        putAlias(index, "Common", "common");
        putAlias(index, "Copper", "copper");
        putAlias(index, "Founder's", "founder_s");

        // Display-name synonyms, historical aliases, and common upstream forms.
        putAlias(index, "dB", "dannybstyle");
        putAlias(index, "Snowman", "julianclark");
        putAlias(index, "Realms MapMaker", "mapmaker");
        putAlias(index, "Millionth Customer", "millionthsale");
        putAlias(index, "Spade", "mrmessiah");
        putAlias(index, "Scrolls Champion", "scrollschamp");
        putAlias(index, "Chinese Translator", "translator_chinese");
        putAlias(index, "Mojang Studios", "mojang_new");
        putAlias(index, "Classic Mojang", "mojang_old");
        putAlias(index, "Mojang Classic", "mojang_old");
        putAlias(index, "Cheapsh0t's", "cheapsh0t");
        putAlias(index, "The Pan", "pan");
        putAlias(index, "Eyeblossom", "mojang_office");
        putAlias(index, "Cherry Blossom Cape", "cherry_blossom");
        return Map.copyOf(index);
    }

    /// Adds one alias/synonym to the compact index.
    ///
    /// @param index the mutable index under construction
    /// @param alias the alias or synonym
    /// @param key   the canonical key suffix
    private static void putAlias(Map<String, String> index, String alias, String key) {
        String compact = compact(alias);
        if (!compact.isEmpty()) {
            String previous = index.put(compact, key);
            if (previous != null && !previous.equals(key)) {
                throw new IllegalStateException("Ambiguous cape alias: " + alias);
            }
        }
    }

    /// Converts an alias to a lowercase underscore-separated identifier.
    ///
    /// This is only a fallback for future aliases; official aliases and
    /// synonyms are resolved through [#COMPACT_INDEX].
    ///
    /// @param value the raw alias
    /// @return the slug, or an empty string
    private static String slugify(String value) {
        String replaced = Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_");
        return replaced.replaceAll("^_+|_+$", "");
    }

    /// Returns whether a translation exists for the given key.
    ///
    /// @param key the canonical key suffix
    /// @return `true` when `account.cape.name.<key>` is defined
    private static boolean hasTranslation(String key) {
        return I18n.hasKey("account.cape.name." + key);
    }

    /// Returns whether a bundled preview exists for the given key.
    ///
    /// @param key the canonical key suffix
    /// @return `true` when the resource exists on the classpath
    private static boolean hasBundledTexture(String key) {
        return CapeCatalog.class.getResource(RESOURCE_PREFIX + key + ".png") != null;
    }

    /// Returns the classpath path of the bundled preview for a key.
    ///
    /// Only the twelve verified real cape textures are used. The separate
    /// `none.png` placeholder is intentionally never resolved here.
    ///
    /// @param key the canonical key suffix
    /// @return the resource path, or `null` when no bundled preview exists
    private static @Nullable String resolveResource(String key) {
        if (key.isEmpty() || "none".equals(key)) {
            return null;
        }
        String path = RESOURCE_PREFIX + key + ".png";
        return CapeCatalog.class.getResource(path) != null ? path : null;
    }

    /// Resolves the localized display name for an alias.
    ///
    /// @param raw the cleaned raw alias
    /// @param key the canonical key suffix
    /// @return the localized display name
    private static String resolveName(String raw, String key) {
        if (!key.isEmpty()) {
            String translationKey = "account.cape.name." + key;
            if (I18n.hasKey(translationKey)) {
                return i18n(translationKey);
            }
        }
        return raw;
    }

    /// Resolves the secondary description for an alias.
    ///
    /// @param raw the cleaned raw alias
    /// @return the localized description
    private static String resolveDescription(String raw) {
        Matcher minecon = MINECON_PATTERN.matcher(raw);
        if (minecon.find()) {
            return i18n("account.skin.cape.minecon.description", minecon.group(1));
        }
        return i18n("account.skin.cape.description");
    }

    /// Removes control characters and bounds the display length of an alias.
    ///
    /// @param alias the raw alias
    /// @return a safe display string, possibly empty
    private static String cleanDisplayAlias(@Nullable String alias) {
        if (alias == null) {
            return "";
        }
        String cleaned = alias.strip().replaceAll("\\p{Cntrl}", "");
        if (cleaned.length() <= MAX_RAW_ALIAS_LENGTH) {
            return cleaned;
        }
        return cleaned.substring(0, MAX_RAW_ALIAS_LENGTH) + "…";
    }
}
