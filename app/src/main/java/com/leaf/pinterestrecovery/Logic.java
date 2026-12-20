package com.leaf.pinterestrecovery;

import org.json.*;
import java.text.Normalizer;
import java.util.*;

/** Logique pure : classification, recherche, format d'échange leaf-pinterest-exchange. */
public final class Logic {
    private Logic() {}

    public static String norm(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s.toLowerCase(Locale.FRANCE), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
    public static boolean matches(String haystack, String query) {
        String h = norm(haystack);
        for (String w : norm(query).trim().split("\\s+")) if (!w.isEmpty() && !h.contains(w)) return false;
        return true;
    }
    public static String ext(String name) {
        if (name == null) return "";
        String n = name.toLowerCase(Locale.ROOT);
        int q = n.indexOf('?'); if (q >= 0) n = n.substring(0, q);
        int d = n.lastIndexOf('.');
        return d >= 0 && d < n.length() - 1 ? n.substring(d + 1) : "";
    }
    /** image / video / gif / audio / document / lien / autre */
    public static String typeOf(String mime, String nameOrUrl) {
        String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        String e = ext(nameOrUrl);
        if (m.equals("image/gif") || e.equals("gif")) return "gif";
        if (m.startsWith("image/") || Arrays.asList("jpg","jpeg","png","webp","bmp","heic","avif").contains(e)) return "image";
        if (m.startsWith("video/") || Arrays.asList("mp4","webm","mkv","mov","avi","3gp").contains(e)) return "video";
        if (m.startsWith("audio/") || Arrays.asList("mp3","wav","ogg","m4a","flac","aac").contains(e)) return "audio";
        if (nameOrUrl != null && (nameOrUrl.startsWith("http://") || nameOrUrl.startsWith("https://"))
            && (m.isEmpty() || m.equals("text/plain"))) return "lien";
        if (m.startsWith("text/") || m.contains("pdf") || m.contains("document") || m.contains("spreadsheet")
            || Arrays.asList("pdf","txt","md","doc","docx","xls","xlsx","odt","csv","json","zip","rar","7z","apk").contains(e)) return "document";
        if (nameOrUrl != null && (nameOrUrl.startsWith("http://") || nameOrUrl.startsWith("https://"))) return "lien";
        return "autre";
    }
    public static String typeLabel(String t) {
        switch (t) {
            case "image": return "🖼 Image"; case "video": return "▶ Vidéo"; case "gif": return "🎞 GIF";
            case "audio": return "🎵 Audio"; case "document": return "📄 Document"; case "lien": return "🔗 Lien";
            default: return "📦 Fichier";
        }
    }
    public static String sourceOf(String url) {
        if (url == null) return "Local";
        String u = url.toLowerCase(Locale.ROOT);
        if (u.contains("pinterest.") || u.contains("pin.it")) return "Pinterest";
        if (u.contains("instagram.")) return "Instagram";
        if (u.contains("youtube.") || u.contains("youtu.be")) return "YouTube";
        if (u.contains("tiktok.")) return "TikTok";
        if (u.contains("reddit.")) return "Reddit";
        if (u.contains("facebook.") || u.contains("fb.watch")) return "Facebook";
        if (u.contains("x.com") || u.contains("twitter.")) return "X";
        if (u.contains("wikimedia.") || u.contains("wikipedia.")) return "Wikimedia";
        if (u.startsWith("http")) return "Web";
        return "Local";
    }
    /** Type de lien Pinterest : épingle, tableau, profil, recherche, lien court, autre. */
    public static String pinterestKind(String url) {
        if (url == null) return "autre";
        String u = url.toLowerCase(Locale.ROOT);
        if (u.contains("pin.it")) return "lien court Pinterest";
        if (!u.contains("pinterest.")) return "lien web";
        if (u.contains("/pin/")) return "épingle Pinterest";
        if (u.contains("/search/")) return "recherche Pinterest";
        String path = u.replaceAll("^https?://[^/]+", "").replaceAll("\\?.*$", "");
        String[] parts = path.split("/");
        int seg = 0; for (String p : parts) if (!p.isEmpty()) seg++;
        if (seg >= 2) return "tableau Pinterest";
        if (seg == 1) return "profil Pinterest";
        return "Pinterest";
    }
    /** Destination Leaf conseillée selon source et type. */
    public static String suggestedLeaf(String source, String type) {
        if ("Pinterest".equals(source)) return "LeafPinterestRecovery";
        if ("Instagram".equals(source)) return "LeafInstagramRecovery";
        if ("YouTube".equals(source)) return "LeafYoutubeRecovery";
        if ("image".equals(type)) return "LeafMeme (si mème) ou rester ici";
        if ("video".equals(type) || "gif".equals(type)) return "LeafGIF";
        return "Rester dans LeafRecovery";
    }
    public static String humanSize(long bytes) {
        if (bytes < 1024) return bytes + " o";
        if (bytes < 1024 * 1024) return String.format(Locale.FRANCE, "%.1f Ko", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.FRANCE, "%.1f Mo", bytes / 1048576.0);
        return String.format(Locale.FRANCE, "%.2f Go", bytes / 1073741824.0);
    }
    public static String titleFromUrl(String url) {
        if (url == null || url.isEmpty()) return "Lien sans titre";
        String u = url.replaceAll("\\?.*$", "");
        String last = u.substring(u.lastIndexOf('/') + 1);
        try { last = java.net.URLDecoder.decode(last, "UTF-8"); } catch (Exception ignored) {}
        last = last.replaceAll("[-_]+", " ").replaceAll("\\.(jpg|jpeg|png|webp|gif|mp4|webm|html?)$", "").trim();
        if (last.length() < 3 || last.matches("[0-9a-fA-F ]+")) {
            String host = url.replaceAll("^https?://(www\\.)?", "").replaceAll("/.*$", "");
            return sourceOf(url) + " — " + host;
        }
        return Character.toUpperCase(last.charAt(0)) + last.substring(1);
    }

    public static class ExchangeItem {
        public String id = "", type = "", title = "", description = "", category = "",
            board = "", sourceUrl = "", mediaUrl = "", tags = "";
    }
    /** Lit le format leaf-pinterest-exchange (LeafMeme/LeafGIF) et les variantes génériques. */
    public static List<ExchangeItem> parseExchange(String json) throws Exception {
        List<ExchangeItem> out = new ArrayList<>();
        json = json.trim();
        JSONArray arr;
        if (json.startsWith("[")) arr = new JSONArray(json);
        else {
            JSONObject root = new JSONObject(json);
            arr = root.optJSONArray("items");
            if (arr == null) arr = root.optJSONArray("data");
            if (arr == null) arr = root.optJSONArray("pins");
            if (arr == null) { arr = new JSONArray(); arr.put(root); }
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            ExchangeItem it = new ExchangeItem();
            it.id = first(o, "id", "pinId", "key");
            it.type = first(o, "type", "kind", "mediaType");
            it.title = first(o, "title", "name", "label", "caption");
            it.description = first(o, "description", "desc", "note", "text");
            it.category = first(o, "category", "cat", "collection");
            it.board = first(o, "board", "tableau", "playlist");
            it.sourceUrl = first(o, "sourceUrl", "source_url", "url", "link", "href", "pinUrl");
            it.mediaUrl = first(o, "mediaUrl", "media_url", "imageUrl", "image", "videoUrl", "video", "src", "coverUrl");
            it.tags = first(o, "tags", "keywords");
            if (it.mediaUrl.equals(it.sourceUrl)) it.mediaUrl = "";
            if (it.title.isEmpty()) it.title = titleFromUrl(!it.sourceUrl.isEmpty() ? it.sourceUrl : it.mediaUrl);
            if (it.type.isEmpty()) it.type = typeOf("", !it.mediaUrl.isEmpty() ? it.mediaUrl : it.sourceUrl);
            if (it.category.isEmpty()) it.category = it.board;
            if (!it.sourceUrl.isEmpty() || !it.mediaUrl.isEmpty() || !it.title.isEmpty()) out.add(it);
        }
        return out;
    }
    private static String first(JSONObject o, String... keys) {
        for (String k : keys) {
            Object v = o.opt(k);
            if (v instanceof String && !((String) v).trim().isEmpty()) return ((String) v).trim();
            if (v instanceof JSONArray) {
                StringBuilder sb = new StringBuilder();
                JSONArray a = (JSONArray) v;
                for (int i = 0; i < a.length(); i++) { if (sb.length() > 0) sb.append(", "); sb.append(a.optString(i)); }
                if (sb.length() > 0) return sb.toString();
            }
        }
        return "";
    }
    public static JSONObject exchangeJson(String app, List<ExchangeItem> items) throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", "leaf-pinterest-exchange"); root.put("version", 1); root.put("app", app);
        JSONArray arr = new JSONArray();
        for (ExchangeItem it : items) {
            JSONObject o = new JSONObject();
            o.put("id", it.id); o.put("type", it.type); o.put("title", it.title);
            o.put("description", it.description); o.put("category", it.category);
            o.put("board", it.board); o.put("sourceUrl", it.sourceUrl);
            o.put("mediaUrl", it.mediaUrl); o.put("tags", it.tags);
            arr.put(o);
        }
        root.put("items", arr);
        return root;
    }

    /** Extrait toutes les URL d'un texte collé/partagé (plusieurs liens d'un coup). */
    public static List<String> extractUrls(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        java.util.regex.Matcher m = java.util.regex.Pattern
            .compile("https?://[^\\s\"'<>]+").matcher(text);
        while (m.find()) {
            String u = m.group().replaceAll("[.,;)\\]]+$", "");
            if (!out.contains(u)) out.add(u);
        }
        return out;
    }
    /** Profil ou tableau Pinterest lisible depuis l'URL, "" sinon. */
    public static String pinterestOwner(String url) {
        if (url == null || !url.toLowerCase(Locale.ROOT).contains("pinterest.")) return "";
        String path = url.replaceAll("^https?://[^/]+", "").replaceAll("\\?.*$", "");
        String[] parts = path.split("/");
        List<String> seg = new ArrayList<>();
        for (String p : parts) if (!p.isEmpty()) seg.add(p);
        if (seg.size() >= 2 && !seg.get(0).equals("pin") && !seg.get(0).equals("search"))
            return seg.get(0) + " / " + seg.get(1).replace('-', ' ');
        if (seg.size() == 1 && !seg.get(0).equals("pin")) return seg.get(0);
        return "";
    }
    /** Catégorie conseillée d'après des mots-clés du titre/description, "" si rien. */
    public static String autoCategory(String text) {
        String t = norm(text);
        String[][] rules = {
            {"Recettes", "recette cuisine gateau plat repas dessert"},
            {"Maison", "salon cuisine chambre decoration meuble maison jardin"},
            {"Mode", "robe tenue mode coiffure maquillage ongles tatouage"},
            {"Animaux", "chat chien animal oiseau poisson"},
            {"Humour", "meme drole humour blague"},
            {"Jeux vidéo", "jeu video gaming console pokemon minecraft"},
            {"DIY", "diy bricolage fait main tutoriel couture tricot"},
            {"Fonds d'écran", "fond ecran wallpaper arriere plan"},
            {"Documents", "facture contrat document pdf rapport"},
            {"Captures", "capture screenshot ecran"},
        };
        for (String[] r : rules)
            for (String w : r[1].split(" ")) if (t.contains(w)) return r[0];
        return "";
    }
    /** Clé de doublon exact : même lien, ou même nom + même taille. */
    public static String duplicateKey(String link, String name, long size) {
        if (link != null && !link.isEmpty()) return "L:" + link;
        return "F:" + norm(name) + "|" + size;
    }
    /** Sources reconnues pour les filtres. */
    public static final String[] SOURCES = {"Pinterest","Instagram","YouTube","TikTok","Reddit","Facebook","X","Wikimedia","Web","Local"};
}
