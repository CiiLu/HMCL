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

import org.jetbrains.annotations.NotNullByDefault;
import org.junit.jupiter.api.Test;

import static org.jackhuang.hmcl.util.i18n.I18n.i18n;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/// Tests the cape alias mapping and bundled resource resolution.
@NotNullByDefault
public final class CapeCatalogTest {
    /// Verifies that all official aliases resolve to their canonical translation keys.
    @Test
    public void resolvesOfficialAliases() {
        assertEquals("follower_s", CapeCatalog.findKey("Follower's"));
        assertEquals("founder_s", CapeCatalog.findKey("Founder's"));
        assertEquals("mojang_new", CapeCatalog.findKey("Mojang-new"));
        assertEquals("mojang_old", CapeCatalog.findKey("Mojang-old"));
        assertEquals("mrmessiah", CapeCatalog.findKey("MrMessiah"));
        assertEquals("scrollschamp", CapeCatalog.findKey("ScrollsChamp"));
        assertEquals("translator_chinese", CapeCatalog.findKey("Translator-chinese"));
        assertEquals("millionthsale", CapeCatalog.findKey("MillionthSale"));
        assertEquals("mcc_15th_year", CapeCatalog.findKey("MCC 15th Year"));
        assertEquals("minecon2016", CapeCatalog.findKey("Minecon2016"));
        assertEquals("vanilla", CapeCatalog.findKey("Vanilla"));
    }

    /// Verifies display-name synonyms and the historical Cherry Blossom alias.
    @Test
    public void resolvesSynonymsAndHistoricalAliases() {
        assertEquals("dannybstyle", CapeCatalog.findKey("dB"));
        assertEquals("julianclark", CapeCatalog.findKey("Snowman"));
        assertEquals("mapmaker", CapeCatalog.findKey("Realms MapMaker"));
        assertEquals("millionthsale", CapeCatalog.findKey("Millionth Customer"));
        assertEquals("mrmessiah", CapeCatalog.findKey("Spade"));
        assertEquals("scrollschamp", CapeCatalog.findKey("Scrolls Champion"));
        assertEquals("translator_chinese", CapeCatalog.findKey("Chinese Translator"));
        assertEquals("mojang_new", CapeCatalog.findKey("Mojang Studios"));
        assertEquals("mojang_old", CapeCatalog.findKey("Classic Mojang"));
        assertEquals("pan", CapeCatalog.findKey("The Pan"));
        assertEquals("cherry_blossom", CapeCatalog.findKey("Cherry Blossom Cape"));
    }

    /// Verifies compact normalization, Unicode width folding and trailing "Cape" handling.
    @Test
    public void normalizesAliases() {
        assertEquals("minecon2016", CapeCatalog.compact("Ｍｉｎｅｃｏｎ２０１６"));
        assertEquals("minecon2016", CapeCatalog.findKey("Minecon 2016"));
        assertEquals("minecon2016", CapeCatalog.findKey("Minecon 2016 Cape"));
        assertEquals("follower_s", CapeCatalog.findKey("Follower’s"));
        assertEquals("cheapsh0t", CapeCatalog.findKey("Cheapsh0t's"));
        assertEquals("mojang_new", CapeCatalog.findKey("MOJANG_NEW"));
    }

    /// Verifies that bundled textures are used only for real capes, never for "none".
    @Test
    public void resolvesBundledResources() {
        assertNotNull(CapeCatalog.resolve("Migrator").resourcePath());
        assertNotNull(CapeCatalog.resolve("15th Anniversary").resourcePath());
        assertNotNull(CapeCatalog.resolve("Cherry Blossom").resourcePath());
        assertNotNull(CapeCatalog.resolve("Mojang Office").resourcePath());
        assertNull(CapeCatalog.resolve("Minecon2016").resourcePath());
        assertNull(CapeCatalog.resolve("Founder's").resourcePath());
        assertNull(CapeCatalog.resolve("Vanilla").resourcePath());
        assertNull(CapeCatalog.resolve("none").resourcePath());
        assertNull(CapeCatalog.resolve("definitely-unknown").resourcePath());
    }

    /// Verifies real Vanilla and Founder's capes are never collapsed into "no cape".
    @Test
    public void keepsDefaultStateSeparateFromRealCapes() {
        assertEquals(i18n("account.cape.name.vanilla"), CapeCatalog.resolve("Vanilla").name());
        assertEquals(i18n("account.cape.name.founder_s"), CapeCatalog.resolve("Founder's").name());
        assertFalse(i18n("account.cape.name.vanilla").equals(i18n("account.skin.cape.none")));
        assertFalse("founder_s".equals(CapeCatalog.findKey("Minecon 2017")));
        assertFalse("founder_s".equals(CapeCatalog.findKey("Minecon 2018")));
        assertFalse("founder_s".equals(CapeCatalog.findKey("Minecon 2019")));
    }

    /// Verifies unknown and blank aliases never throw and preserve useful text.
    @Test
    public void handlesUnknownAndBlankAliases() {
        CapeCatalog.CapeInfo unknown = CapeCatalog.resolve("Oxeye");
        assertEquals("Oxeye", unknown.name());
        assertNull(unknown.resourcePath());
        assertTrue(unknown.description().contains(i18n("account.skin.cape.description")));

        assertEquals(i18n("account.skin.cape.unknown"), CapeCatalog.resolve(null).name());
        assertEquals(i18n("account.skin.cape.unknown"), CapeCatalog.resolve("   ").name());
        assertEquals("Minecon 2019", CapeCatalog.resolve("Minecon 2019").name());
        assertTrue(CapeCatalog.resolve("Minecon 2019").description().contains("2019"));
        assertEquals("X".repeat(64) + "…", CapeCatalog.resolve("X".repeat(80)).name());
    }
}
