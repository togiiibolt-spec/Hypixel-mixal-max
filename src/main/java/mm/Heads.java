package mm;

import static mm.MultiMode.*;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

/** Reads head lists (a name line followed by a /give command) from plugins/Mixalmix/heads/*.txt. */
public class Heads {
    private static final Pattern VALUE = Pattern.compile("eyJ[A-Za-z0-9+/=]{40,}");
    private static final Pattern URL_PATTERN = Pattern.compile("https?://textures\\.minecraft\\.net/texture/([0-9a-f]+)");
    private final MultiMode mm;
    final Map<String, String> textures = new LinkedHashMap<>();

    Heads(MultiMode mm) {
        this.mm = mm;
        load();
    }

    void load() {
        textures.clear();
        File dir = new File(mm.getDataFolder(), "heads");
        dir.mkdirs();
        File[] files = dir.listFiles((d, n) -> n.toLowerCase().endsWith(".txt"));
        if (files == null) return;
        Arrays.sort(files);
        for (File f : files) {
            try {
                String name = "Head";
                for (String raw : Files.readString(f.toPath(), StandardCharsets.UTF_8).split("\\R")) {
                    String line = raw.trim();
                    Matcher v = VALUE.matcher(line);
                    if (v.find()) {
                        String url = url(v.group());
                        if (url == null) continue;
                        String key = name;
                        for (int n = 2; textures.containsKey(key); n++) key = name + " " + n;
                        textures.put(key, url);
                    } else if (!line.isEmpty() && !line.startsWith("/") && line.length() < 60) {
                        name = line.replaceAll(":$", "");
                    }
                }
            } catch (IOException ex) { mm.getLogger().warning("Could not read " + f.getName() + " (save it as UTF-8)"); }
        }
    }

    private static String url(String base64) {
        try {
            Matcher m = URL_PATTERN.matcher(new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8));
            return m.find() ? "https://textures.minecraft.net/texture/" + m.group(1) : null;
        } catch (IllegalArgumentException ex) { return null; }
    }

    /** A head showing the named texture, or a plain head if unknown. */
    ItemStack head(String name, String title, String... lore) {
        ItemStack i = item(Material.PLAYER_HEAD, title, lore);
        String url = textures.get(name);
        if (url == null) return i;
        try {
            PlayerProfile profile = Bukkit.createPlayerProfile(UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8)), "mm_head");
            PlayerTextures t = profile.getTextures();
            t.setSkin(new URL(url));
            profile.setTextures(t);
            SkullMeta m = (SkullMeta) i.getItemMeta();
            m.setOwnerProfile(profile);
            i.setItemMeta(m);
        } catch (IOException ex) { mm.getLogger().warning("Bad texture for " + name); }
        return i;
    }

    /** Which head a SkyBlock set wears: the owner's choice, a matching name, or the next in the list. */
    String forSet(int set, String setName) {
        String chosen = mm.data.getString("sb.sethead." + set);
        if (chosen != null && textures.containsKey(chosen)) return chosen;
        List<String> names = new ArrayList<>(textures.keySet());
        if (names.isEmpty()) return null;
        for (String n : names) if (n.toLowerCase().contains(setName.toLowerCase())) return n;
        return names.get(set % names.size());
    }

    void menu(Player p, int page) {
        List<String> names = new ArrayList<>(textures.keySet());
        Menu m = new Menu("Heads " + (page + 1), 6);
        for (int i = 0; i < 45 && page * 45 + i < names.size(); i++) {
            String n = names.get(page * 45 + i);
            m.set(i, head(n, "&e" + n, "&7Click to get"), e -> give(p, head(n, "&e" + n)));
        }
        if (page > 0) m.set(45, item(Material.ARROW, "&ePrevious"), e -> menu(p, page - 1));
        if (names.size() > (page + 1) * 45) m.set(53, item(Material.ARROW, "&eNext"), e -> menu(p, page + 1));
        m.open(p);
    }
}
