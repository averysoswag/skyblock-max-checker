package dev.maxcheck;

import com.google.gson.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** Turns a SkyBlock item's data into a list of done / not done upgrades. */
public final class Checklist {
    public record Entry(boolean done, String text) {}
    public record Result(String title, List<Entry> entries, List<String> notes) {}

    private static final Set<String> WITHER_BLADES = Set.of("HYPERION", "ASTRAEA", "SCYLLA", "VALKYRIE", "NECRON_BLADE");
    private static final Set<String> WOODEN = Set.of("WOOD_SWORD", "ASPECT_OF_THE_JERRY", "ASPECT_OF_THE_JERRY_SIGNATURE",
            "SWORD_OF_BAD_HEALTH", "TACTICIAN_SWORD", "SCORPION_FOIL", "SWORD_OF_REVELATIONS", "GREAT_SPOOK_SWORD");
    private static final JsonObject ENCHANTS = loadEnchants();
    private static volatile Map<String, JsonObject> items = Map.of();
    private static volatile boolean loading;
    private static volatile boolean failed;

    private static JsonObject loadEnchants() {
        try (Reader r = new InputStreamReader(Checklist.class.getResourceAsStream("/assets/maxcheck/enchants.json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Downloads Hypixel's public item list in the background (no API key needed). */
    public static void fetchItems() {
        if (loading || !items.isEmpty()) return;
        loading = true;
        failed = false;
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.hypixel.net/v2/resources/skyblock/items"))
                .timeout(Duration.ofSeconds(30)).build();
        HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept(response -> {
            Map<String, JsonObject> map = new HashMap<>();
            for (JsonElement e : JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("items")) {
                JsonObject o = e.getAsJsonObject();
                map.put(o.get("id").getAsString(), o);
            }
            items = map;
        }).whenComplete((v, error) -> {
            failed = error != null || items.isEmpty();
            loading = false;
        });
    }

    /** Returns null if the stack has no upgrades. */
    public static Result of(ItemStack stack) {
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return null;
        CompoundTag tag = custom.copyTag();
        String id = tag.getStringOr("id", "");
        if (id.isEmpty()) return null;

        String title = stack.getHoverName().getString();
        JsonObject info = items.get(id);
        if (info == null) {
            fetchItems();
            String note = loading ? "Downloading item data, one moment..."
                    : failed ? "Couldn't download item data. Press the key again." : "Unknown item: " + id;
            return new Result(title, List.of(), List.of(note));
        }
        String category = info.has("category") ? info.get("category").getAsString() : "";
        if (category.startsWith("DUNGEON ")) category = category.substring(8);
        category = category.replace(' ', '_');
        if (category.equals("HOE") || (category.equals("AXE") && (id.contains("DICER") || id.contains("CHOPPER")))) {
            category = "FARMING_TOOL";
        }
        if (category.equals("ACCESSORY")) return null;

        boolean weapon = Set.of("SWORD", "LONGSWORD", "BOW", "FISHING_WEAPON", "GAUNTLET").contains(category);
        boolean armor = Set.of("HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "CARNIVAL_MASK").contains(category);
        boolean equipment = Set.of("NECKLACE", "CLOAK", "BELT", "GLOVES", "BRACELET").contains(category);
        boolean farming = category.equals("FARMING_TOOL");
        boolean drill = category.equals("DRILL");
        boolean tool = farming || drill || Set.of("PICKAXE", "AXE", "SHOVEL", "FISHING_ROD", "VACUUM").contains(category);
        boolean wand = category.equals("WAND");
        boolean shears = category.equals("SHEARS");
        boolean deployable = category.equals("DEPLOYABLE");

        List<Entry> list = new ArrayList<>();
        ItemLore loreComponent = stack.get(DataComponents.LORE);
        String lore = loreComponent == null ? "" : String.join("\n",
                loreComponent.lines().stream().map(c -> c.getString()).toList());

        if (weapon || armor || equipment || tool || wand || deployable || shears) {
            flag(list, tag, "rarity_upgrades", "Recombobulator 3000");
        }
        if (weapon || armor) {
            int books = tag.getIntOr("hot_potato_count", 0);
            list.add(new Entry(books >= 10, "Hot Potato Books " + Math.min(books, 10) + "/10"));
            list.add(new Entry(books >= 15, "Fuming Potato Books " + Math.max(0, Math.min(books - 10, 5)) + "/5"));
        }
        if (weapon) flag(list, tag, "art_of_war_count", "The Art of War");
        if (armor) flag(list, tag, "artOfPeaceApplied", "The Art of Peace");
        if (weapon || farming) flag(list, tag, "stats_book", "Book of Stats");
        if (weapon || armor || equipment || tool) {
            String reforge = tag.getStringOr("modifier", "");
            list.add(new Entry(!reforge.isEmpty(), reforge.isEmpty() ? "Apply a reforge" : "Reforged: " + reforge));
        }

        if (id.contains("MIDAS_SWORD") || id.contains("MIDAS_STAFF")) {
            long target = (id.contains("STAFF") ? 100_000_000L : 50_000_000L) * (id.startsWith("STARRED") ? 5 : 1);
            long paid = tag.getLongOr("winning_bid", 0) + tag.getLongOr("additional_coins", 0);
            list.add(new Entry(paid >= target, "Coins put into Midas " + paid + "/" + target));
        }
        if (id.equals("CROWN_OF_AVARICE")) {
            long coins = tag.getLongOr("collected_coins", 0);
            list.add(new Entry(coins >= 1_000_000_000L, "Coins collected " + coins + "/1000000000"));
        }
        stars(tag, info, list);
        if (info.has("dungeon_item_conversion_cost")) {
            list.add(new Entry(tag.contains("dungeon_item") || tag.getIntOr("dungeon_item_level", 0) > 0,
                    "Convert to Dungeon Item"));
        }
        prestige(info, list);
        gems(tag, info, list);

        if (WITHER_BLADES.contains(id)) {
            ListTag scrolls = tag.getListOrEmpty("ability_scroll");
            Set<String> have = new HashSet<>();
            for (int i = 0; i < scrolls.size(); i++) have.add(scrolls.getStringOr(i, ""));
            for (String s : List.of("IMPLOSION_SCROLL", "SHADOW_WARP_SCROLL", "WITHER_SHIELD_SCROLL")) {
                list.add(new Entry(have.contains(s), pretty(s.toLowerCase(Locale.ROOT))));
            }
        }
        if (lore.contains("RIGHT CLICK") && info.has("gemstone_slots")) {
            list.add(new Entry(!tag.getStringOr("power_ability_scroll", "").isEmpty(), "Gemstone Power Scroll"));
        }
        if (id.equals("ASPECT_OF_THE_END") || id.equals("ASPECT_OF_THE_VOID")) {
            flag(list, tag, "ethermerge", "Etherwarp Conduit + Merger");
        }
        if (id.equals("ASPECT_OF_THE_END") || id.equals("ASPECT_OF_THE_VOID") || lore.contains("Transmission")) {
            count(list, tag, "tuned_transmission", 4, "Transmission Tuners");
        }
        if (category.equals("AXE") || WOODEN.contains(id)) flag(list, tag, "wood_singularity_count", "Wood Singularity");
        if (wand || deployable) count(list, tag, "mana_disintegrator_count", 10, "Mana Disintegrators");
        if (deployable) flag(list, tag, "jalapeno_count", "Jalapeno Book");
        if (farming) {
            count(list, tag, "farming_for_dummies_count", 5, "Farming for Dummies");
            count(list, tag, "levelable_overclocks", 10, "Overclocker 3000");
        }
        if (farming || category.equals("AXE") || category.equals("FISHING_ROD")) {
            boolean boosted = !tag.getCompoundOrEmpty("booster_tiers").isEmpty() || !tag.getListOrEmpty("boosters").isEmpty();
            list.add(new Entry(boosted, "Booster (type and tier are your choice; check the tier)"));
        }
        if (category.equals("VACUUM")) count(list, tag, "bookworm_books", 5, "Bookworm's Favorite Books (detection unverified)");
        if (drill) {
            count(list, tag, "polarvoid", 5, "Polarvoid Books");
            part(list, tag, "drill_part_engine", "Drill engine");
            part(list, tag, "drill_part_fuel_tank", "Drill fuel tank");
            part(list, tag, "drill_part_upgrade_module", "Drill upgrade module");
        }
        if (drill || id.startsWith("DIVAN_") || id.equals("PENDANT_OF_DIVAN")) {
            flag(list, tag, "divan_powder_coating", "Divan's Powder Coating");
        }
        if (category.equals("FISHING_ROD")) {
            for (String slot : List.of("line", "hook", "sinker")) {
                String installed = tag.getCompoundOrEmpty(slot).getStringOr("part", "");
                list.add(new Entry(!installed.isEmpty(), "Rod " + slot + (installed.isEmpty() ? "" : ": " + pretty(installed))));
            }
        }

        enchants(tag.getCompoundOrEmpty("enchantments"), category, id, list);

        if (weapon || armor) list.add(new Entry(!tag.getCompoundOrEmpty("runes").isEmpty(), "Rune (cosmetic)"));
        if (armor || equipment) list.add(new Entry(!tag.getStringOr("dye_item", "").isEmpty(), "Dye (cosmetic)"));
        if (armor) list.add(new Entry(!tag.getStringOr("skin", "").isEmpty(), "Skin (cosmetic, if one exists)"));

        if (list.isEmpty()) return null;
        return new Result(title, list, List.of(
                "Reforge, parts, boosters and cosmetics are your choice.",
                "Not proven complete: new or one-off upgrades may be missing."));
    }

    private static void flag(List<Entry> list, CompoundTag tag, String key, String label) {
        list.add(new Entry(tag.getIntOr(key, 0) > 0, label));
    }

    private static void count(List<Entry> list, CompoundTag tag, String key, int max, String label) {
        int have = tag.getIntOr(key, 0);
        list.add(new Entry(have >= max, label + " " + Math.min(have, max) + "/" + max));
    }

    private static void part(List<Entry> list, CompoundTag tag, String key, String label) {
        String installed = tag.getStringOr(key, "");
        list.add(new Entry(!installed.isEmpty(), label + (installed.isEmpty() ? "" : ": " + pretty(installed))));
    }

    private static void prestige(JsonObject info, List<Entry> list) {
        Set<String> visited = new HashSet<>();
        JsonObject current = info;
        while (current != null && current.has("prestige")) {
            String next = current.getAsJsonObject("prestige").get("item_id").getAsString();
            if (!visited.add(next)) break;
            list.add(new Entry(false, "Prestige to " + pretty(next.toLowerCase(Locale.ROOT)) + ", then star it again"));
            current = items.get(next);
        }
    }

    private static void stars(CompoundTag tag, JsonObject info, List<Entry> list) {
        if (!info.has("upgrade_costs")) return;
        int max = info.getAsJsonArray("upgrade_costs").size();
        int have = Math.max(tag.getIntOr("upgrade_level", 0), tag.getIntOr("dungeon_item_level", 0));
        list.add(new Entry(have >= max, "Essence stars " + Math.min(have, max) + "/" + max));
        boolean dungeon = info.has("dungeon_item") && info.get("dungeon_item").getAsBoolean();
        if (dungeon && max == 5) {
            String[] names = {"First", "Second", "Third", "Fourth", "Fifth"};
            for (int i = 0; i < 5; i++) {
                list.add(new Entry(have >= 6 + i, names[i] + " Master Star"));
            }
        }
    }

    private static void gems(CompoundTag tag, JsonObject info, List<Entry> list) {
        if (!info.has("gemstone_slots")) return;
        CompoundTag gems = tag.getCompoundOrEmpty("gems");
        Map<String, Integer> seen = new HashMap<>();
        for (JsonElement e : info.getAsJsonArray("gemstone_slots")) {
            String type = e.getAsJsonObject().get("slot_type").getAsString();
            int index = seen.merge(type, 1, Integer::sum) - 1;
            String key = type + "_" + index;
            if (e.getAsJsonObject().has("costs")) {
                ListTag unlocked = gems.getListOrEmpty("unlocked_slots");
                boolean open = gems.contains(key);
                for (int i = 0; i < unlocked.size(); i++) open |= unlocked.getStringOr(i, "").equals(key);
                list.add(new Entry(open, "Unlock " + pretty(type.toLowerCase(Locale.ROOT)) + " slot " + (index + 1)));
            }
            String quality = gems.getStringOr(key, "");
            if (quality.isEmpty()) quality = gems.getCompoundOrEmpty(key).getStringOr("quality", "");
            boolean done = quality.equals("PERFECT");
            String now = quality.isEmpty() ? "empty" : pretty(quality.toLowerCase(Locale.ROOT));
            list.add(new Entry(done, "Perfect gem in " + pretty(type.toLowerCase(Locale.ROOT)) + " slot " + (index + 1)
                    + (done ? "" : " (" + now + ")")));
        }
    }

    private static void enchants(CompoundTag have, String category, String id, List<Entry> list) {
        if (!ENCHANTS.getAsJsonObject("categories").has(category)) return;
        List<String> names = new ArrayList<>();
        ENCHANTS.getAsJsonObject("categories").getAsJsonArray(category).forEach(e -> names.add(e.getAsString()));
        if (!id.startsWith("ASPECT_OF_THE_JERRY")) names.remove("ultimate_jerry");
        if (!id.startsWith("GREAT_SPOOK")) names.remove("great_spook");

        // Only one ultimate can be on an item.
        String ultimate = have.keySet().stream().filter(k -> k.startsWith("ultimate_")).findFirst().orElse("");
        if (names.stream().anyMatch(n -> n.startsWith("ultimate_"))) {
            if (ultimate.isEmpty()) {
                list.add(new Entry(false, "Add an ultimate enchant"));
            } else {
                add(list, ultimate, have.getIntOr(ultimate, 0));
            }
        }
        names.removeIf(n -> n.startsWith("ultimate_"));
        // One For All replaces the normal damage enchants.
        if (ultimate.equals("ultimate_one_for_all")) return;

        for (JsonElement p : ENCHANTS.getAsJsonArray("pools")) {
            List<String> pool = new ArrayList<>();
            p.getAsJsonArray().forEach(e -> { if (names.contains(e.getAsString())) pool.add(e.getAsString()); });
            if (pool.size() < 2) continue;
            names.removeAll(pool);
            String chosen = pool.stream().filter(n -> have.getIntOr(n, 0) > 0).findFirst().orElse("");
            if (chosen.isEmpty()) {
                list.add(new Entry(false, "One of: " + String.join(" / ", pool.stream().map(Checklist::pretty).toList())));
            } else {
                add(list, chosen, have.getIntOr(chosen, 0));
            }
        }
        for (String n : names) {
            if (n.equals("efficiency") && (category.equals("PICKAXE") || category.equals("DRILL"))) {
                int target = id.equals("STONK_PICKAXE") ? 6 : 10;
                int level = have.getIntOr(n, 0);
                list.add(new Entry(level >= target, "Efficiency " + target + (level >= target ? "" : " (have " + level + ", Silex above 5)")));
            } else {
                add(list, n, have.getIntOr(n, 0));
            }
        }
    }

    private static void add(List<Entry> list, String name, int level) {
        JsonObject maxes = ENCHANTS.getAsJsonObject("max");
        if (!maxes.has(name)) {
            list.add(new Entry(true, pretty(name) + " " + level));
            return;
        }
        int max = maxes.get(name).getAsInt();
        boolean done = level >= max;
        String text = pretty(name) + " " + max;
        if (!done) {
            JsonObject table = ENCHANTS.getAsJsonObject("table");
            String source = table.has(name) && table.get(name).getAsInt() >= max ? "enchant table" : "books / leveling";
            if (ENCHANTS.getAsJsonArray("upgrade_items").contains(new JsonPrimitive(name))) source = "top tier needs a special upgrade item";
            text += " (have " + level + ", " + source + ")";
        }
        list.add(new Entry(done, text));
    }

    private static String pretty(String id) {
        StringBuilder out = new StringBuilder();
        for (String word : id.replace("ultimate_", "").split("_")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }
}
