package com.leaf.pinterestrecovery;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * LeafPinterestRecovery 0.4.0 — bibliothèque Pinterest personnelle par partage, liens et JSON, classée images/vidéos.
 * Format historique conservé exactement : getPreferences(0) clé "db",
 * lignes C|base64(catégorie) et I|7 champs base64, fichiers dans filesDir/library.
 * Métadonnées nouvelles en lignes M| additives (ignorées par l'ancienne version).
 * Aucun scraping, aucun téléchargement contourné : partage Android, liens collés,
 * fichiers et JSON choisis par l'utilisateur uniquement.
 */
public class MainActivity extends Activity {
    static final boolean PIN = true;
    static final String AUTHORITY = "com.leaf.pinterestrecovery.files";
    static final int[] ACCENTS = {0xffc52d43, 0xff22c55e, 0xff0ea5e9, 0xfff59e0b, 0xff8b5cf6, 0xffec4899};
    static final String[] ACCENT_NAMES = {"Couleur de l'app","Vert Leaf","Bleu ciel","Orange","Violet","Rose"};

    static class Item {
        String path, name, mime, source, cat, desc, url;
        boolean fav, trash; long added, opened; String tags = "", mediaUrl = "";
        Item(String p, String n, String m, String s, String c, String d, String u) {
            path = p; name = n; mime = m; source = s; cat = c; desc = d; url = u;
        }
        String type() {
            if (path.startsWith("LINK:")) {
                String t = Logic.typeOf(mime, !mediaUrl.isEmpty() ? mediaUrl : url);
                return t.equals("autre") ? "lien" : t;
            }
            return Logic.typeOf(mime, name);
        }
        String link() { return path.startsWith("LINK:") ? dec(path.substring(5)) : url; }
    }

    ArrayList<Item> data = new ArrayList<>();
    ArrayList<String> cats = new ArrayList<>();
    File store;
    LinearLayout body, listHolder;
    String filter = "Toutes", query = "", sort = "Récents d'abord";
    int shown = 40;
    boolean calm;
    String sourceFilter = "", kindFilter = "";
    final java.util.concurrent.ExecutorService thumbPool = java.util.concurrent.Executors.newFixedThreadPool(3);
    boolean dark; int accent, textScale;
    SharedPreferences ui;
    final Map<String, Bitmap> thumbCache = Collections.synchronizedMap(new LinkedHashMap<String, Bitmap>(64, 0.75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) { return size() > 40; }
    });
    final Handler main = new Handler(Looper.getMainLooper());

    int bg() { return dark ? 0xff14101a : 0xfff7f5f8; }
    int card() { return dark ? 0xff211a2e : 0xffffffff; }
    int ink() { return dark ? 0xfff5f0fa : 0xff241b2e; }
    int muted() { return dark ? 0xffb3a6c4 : 0xff6f6478; }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        store = new File(getFilesDir(), "library"); store.mkdirs();
        ui = getSharedPreferences("ui", 0);
        dark = ui.getBoolean("dark", false); accent = ui.getInt("accent", ACCENTS[0]);
        textScale = ui.getInt("textScale", 0); calm = ui.getBoolean("calm", false); shown = calm ? 20 : 40;
        installCrashJournal();
        load(); build(); receive(getIntent());
        String crash = ui.getString("crash", "");
        if (!crash.isEmpty() && !ui.getBoolean("crashSeen", false)) {
            ui.edit().putBoolean("crashSeen", true).apply();
            new AlertDialog.Builder(this).setTitle("Journal de crash")
                .setMessage("Un arrêt inattendu a été noté. Détail dans Outils.\n\n" + firstLines(crash, 5))
                .setPositiveButton("OK", null).show();
        }
    }
    @Override public void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); receive(i); }
    String firstLines(String s, int n) { String[] l = s.split("\n"); StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(n, l.length); i++) sb.append(l[i]).append("\n"); return sb.toString(); }
    void installCrashJournal() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter(); e.printStackTrace(new PrintWriter(sw));
                ui.edit().putString("crash", stamp() + " — " + e + "\n" + sw + "\n---\n" + ui.getString("crash", ""))
                    .putBoolean("crashSeen", false).commit();
            } catch (Exception ignored) {}
            if (prev != null) prev.uncaughtException(t, e);
        });
    }
    String stamp() { return new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(new Date()); }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ---------- persistance (format historique + lignes M additives) ----------
    static String enc(String s) { return Base64.encodeToString((s == null ? "" : s).getBytes(), Base64.NO_WRAP); }
    static String dec(String s) { try { return new String(Base64.decode(s, Base64.DEFAULT), "UTF-8"); } catch (Exception e) { return ""; } }
    void save() {
        StringBuilder b = new StringBuilder();
        for (String c : cats) b.append("C|").append(enc(c)).append("\n");
        for (Item i : data) b.append("I|").append(enc(i.path)).append("|").append(enc(i.name)).append("|")
            .append(enc(i.mime)).append("|").append(enc(i.source)).append("|").append(enc(i.cat)).append("|")
            .append(enc(i.desc)).append("|").append(enc(i.url)).append("\n");
        for (Item i : data) if (i.fav || i.trash || i.added > 0 || i.opened > 0 || !i.tags.isEmpty() || !i.mediaUrl.isEmpty())
            b.append("M|").append(enc(i.path)).append("|").append(i.fav ? 1 : 0).append("|").append(i.added)
             .append("|").append(i.opened).append("|").append(enc(i.tags)).append("|").append(enc(i.mediaUrl))
             .append("|").append(i.trash ? 1 : 0).append("\n");
        getPreferences(0).edit().putString("db", b.toString()).apply();
    }
    void load() {
        data.clear(); cats.clear();
        Map<String, String[]> meta = new HashMap<>();
        String raw = getPreferences(0).getString("db", "");
        for (String l : raw.split("\n")) {
            String[] p = l.split("\\|", -1);
            try {
                if (p[0].equals("C") && p.length >= 2) { String c = dec(p[1]); if (!cats.contains(c)) cats.add(c); }
                else if (p[0].equals("I") && p.length == 8)
                    data.add(new Item(dec(p[1]), dec(p[2]), dec(p[3]), dec(p[4]), dec(p[5]), dec(p[6]), dec(p[7])));
                else if (p[0].equals("M") && p.length >= 8) meta.put(dec(p[1]), p);
            } catch (Exception ignored) {}
        }
        for (Item i : data) {
            String[] p = meta.get(i.path);
            if (p != null) {
                i.fav = p[2].equals("1");
                try { i.added = Long.parseLong(p[3]); i.opened = Long.parseLong(p[4]); } catch (Exception ignored) {}
                i.tags = dec(p[5]); i.mediaUrl = dec(p[6]); i.trash = p[7].equals("1");
            }
            if (!cats.contains(i.cat) && !i.cat.isEmpty()) cats.add(i.cat);
        }
        if (cats.isEmpty()) cats.addAll(Arrays.asList("À classer","Décoration","Mode","Jeux vidéo","Inspirations"));
    }

    // ---------- helpers UI ----------
    GradientDrawable shape(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    TextView text(String s, int size, int color, boolean bold) {
        TextView v = new TextView(this); v.setText(s); v.setTextSize(size + textScale);
        v.setTextColor(color); v.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL); return v;
    }
    LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    void section(String s) { TextView v = text(s, 13, muted(), true); v.setPadding(dp(2), dp(12), dp(2), dp(8)); body.addView(v); }
    void card(String title, String detail, String action, Runnable run) {
        LinearLayout c = column(); c.setPadding(dp(16), dp(14), dp(16), dp(14)); c.setBackground(shape(card(), 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); body.addView(c, lp);
        c.addView(text(title, 16, ink(), true));
        if (detail != null && !detail.isEmpty()) {
            TextView sub = text(detail, 13, muted(), false);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2); sp.topMargin = dp(5); c.addView(sub, sp);
        }
        if (action != null) {
            TextView a = text(action + "  ›", 13, accent, true);
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2); ap.topMargin = dp(9); c.addView(a, ap);
            c.setOnClickListener(v -> { try { run.run(); } catch (Exception e) { toast("Impossible : " + e.getMessage()); } });
        }
    }
    TextView chip(String label, boolean active, Runnable run) {
        TextView c = text(label, 13, active ? 0xffffffff : ink(), true);
        c.setPadding(dp(14), dp(8), dp(14), dp(8)); c.setBackground(shape(active ? accent : card(), 20));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.rightMargin = dp(8); p.bottomMargin = dp(6);
        c.setLayoutParams(p); c.setOnClickListener(v -> run.run()); return c;
    }
    void chipRow(List<String> labels, String active, java.util.function.Consumer<String> onPick) {
        HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this); row.setPadding(0, dp(4), 0, dp(4));
        for (String l : labels) row.addView(chip(l, l.equals(active), () -> onPick.accept(l)));
        hs.addView(row); body.addView(hs);
    }
    void actionRow(String[][] actions) {
        LinearLayout row = new LinearLayout(this);
        for (String[] a : actions) {
            TextView b = text(a[0], 13, 0xffffffff, true); b.setGravity(Gravity.CENTER);
            b.setPadding(dp(6), dp(12), dp(6), dp(12)); b.setBackground(shape(accent, 14));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.rightMargin = dp(8); p.bottomMargin = dp(9); row.addView(b, p);
            final String key = a[1];
            b.setOnClickListener(v -> doAction(key));
        }
        body.addView(row);
    }
    void doAction(String key) {
        switch (key) {
            case "import": pickFiles(); break;
            case "link": addLinkDialog(); break;
            case "json": pickJson(); break;
            case "random": randomItem(); break;
            case "cats": manageCats(); break;
            case "export": exportMenu(); break;
            case "bulk": bulkMenu(); break;
        }
    }

    // ---------- écran principal : tout visible dès l'entrée ----------
    void build() {
        LinearLayout root = column(); root.setBackgroundColor(bg()); setContentView(root);
        LinearLayout head = column(); head.setPadding(dp(19), dp(16), dp(19), dp(12));
        head.setBackgroundColor(dark ? 0xff120a1c : accent);
        head.addView(text(PIN ? "📌  LEAFPINTERESTRECOVERY" : "🍃  LEAFRECOVERY", 13, 0xffffffff, true));
        head.addView(text(PIN ? "Ta bibliothèque Pinterest" : "Récupération & bibliothèque générique", 23, 0xffffffff, true));
        head.addView(text(statsLine(), 12, 0xffe8e2f2, false));
        root.addView(head);
        ScrollView scroll = new ScrollView(this); body = column(); body.setPadding(dp(15), dp(12), dp(15), dp(22));
        scroll.addView(body); root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        EditText search = new EditText(this); search.setSingleLine(true);
        search.setHint(PIN ? "🔎 Chercher une épingle, un tableau, un mot…" : "🔎 Chercher un fichier, un lien, un mot…");
        search.setText(query); search.setSelection(search.length());
        search.setTextColor(ink()); search.setHintTextColor(muted());
        search.setPadding(dp(12), dp(11), dp(12), dp(11)); search.setBackground(shape(card(), 12));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2); sp.bottomMargin = dp(10);
        body.addView(search, sp);
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { query = s.toString(); shown = calm ? 20 : 40;
                main.removeCallbacksAndMessages(null); main.postDelayed(() -> renderList(), 250); }
            public void afterTextChanged(android.text.Editable s) {}
        });
        actionRow(new String[][]{{"⬇ Importer","import"},{"🔗 Lien","link"},{"{ } JSON","json"},{"🎲 Aléatoire","random"}});
        actionRow(new String[][]{{"🗂 Catégories","cats"},{"⬆ Exporter","export"},{"☑ Groupées","bulk"}});

        List<String> filters = new ArrayList<>(Arrays.asList("Toutes","★ Favoris","↺ Récents",
            "🖼 Images","▶ Vidéos","🎞 GIF","🎵 Audio","📄 Documents","🔗 Liens","À classer","🗑 Corbeille"));
        chipRow(filters, filter, f -> { filter = f; shown = calm ? 20 : 40; build(); });
        List<String> catChips = new ArrayList<>();
        for (String c : cats) catChips.add(c + " (" + countIn(c) + ")");
        chipRow(catChips, null, label -> {
            for (String c : cats) if (label.equals(c + " (" + countIn(c) + ")")) { filter = c; shown = calm ? 20 : 40; build(); return; }
        });
        List<String> srcChips = new ArrayList<>(); srcChips.add("Toutes sources");
        for (String src : Logic.SOURCES) {
            int n = 0; for (Item i : data) if (!i.trash && Logic.sourceOf(i.link()).equals(src)) n++;
            if (n > 0) srcChips.add(src + " (" + n + ")");
        }
        if (srcChips.size() > 1) chipRow(srcChips, sourceFilter.isEmpty() ? "Toutes sources" : sourceFilter,
            label -> { sourceFilter = label.equals("Toutes sources") ? "" : label.replaceAll(" \\(\\d+\\)$", "");
                shown = calm ? 20 : 40; build(); });
        if (PIN) {
            List<String> kinds = new ArrayList<>(Arrays.asList("Tous liens","épingle Pinterest","tableau Pinterest",
                "profil Pinterest","recherche Pinterest","lien court Pinterest"));
            chipRow(kinds, kindFilter.isEmpty() ? "Tous liens" : kindFilter,
                k -> { kindFilter = k.equals("Tous liens") ? "" : k; shown = calm ? 20 : 40; build(); });
        }
        chipRow(Arrays.asList("Récents d'abord","Anciens d'abord","Nom A→Z","Nom Z→A","Plus gros d'abord",
            "Plus petits d'abord","★ Favoris d'abord","Source A→Z"), sort,
            s -> { sort = s; build(); });

        listHolder = column(); body.addView(listHolder);
        renderList();
        toolsSection();

    }
    String statsLine() {
        int img = 0, vid = 0, gif = 0, other = 0, fav = 0, trash = 0; long size = 0;
        for (Item i : data) {
            if (i.trash) { trash++; continue; }
            if (i.fav) fav++;
            switch (i.type()) { case "image": img++; break; case "video": vid++; break; case "gif": gif++; break; default: other++; }
            if (!i.path.startsWith("LINK:")) { File f = new File(i.path); if (f.exists()) size += f.length(); }
        }
        return (data.size() - trash) + " élément(s) • " + img + " images • " + vid + " vidéos • " + gif
            + " GIF • " + other + " autres • ★ " + fav + " • " + Logic.humanSize(size) + " en local";
    }
    int countIn(String cat) { int n = 0; for (Item i : data) if (!i.trash && i.cat.equals(cat)) n++; return n; }

    List<Item> visible() {
        List<Item> out = new ArrayList<>();
        for (Item i : data) {
            if (filter.equals("🗑 Corbeille")) { if (!i.trash) continue; }
            else if (i.trash) continue;
            else if (filter.equals("★ Favoris") && !i.fav) continue;
            else if (filter.equals("↺ Récents") && i.opened == 0) continue;
            else if (filter.equals("🖼 Images") && !i.type().equals("image")) continue;
            else if (filter.equals("▶ Vidéos") && !i.type().equals("video")) continue;
            else if (filter.equals("🎞 GIF") && !i.type().equals("gif")) continue;
            else if (filter.equals("🎵 Audio") && !i.type().equals("audio")) continue;
            else if (filter.equals("📄 Documents") && !i.type().equals("document")) continue;
            else if (filter.equals("🔗 Liens") && !i.path.startsWith("LINK:")) continue;
            else if (!filter.equals("Toutes") && !filter.startsWith("★") && !filter.startsWith("↺")
                && !filter.startsWith("🖼") && !filter.startsWith("▶") && !filter.startsWith("🎞")
                && !filter.startsWith("🎵") && !filter.startsWith("📄") && !filter.startsWith("🔗")
                && !i.cat.equals(filter)) continue;
            if (!sourceFilter.isEmpty() && !Logic.sourceOf(i.link()).equals(sourceFilter)) continue;
            if (!kindFilter.isEmpty() && !Logic.pinterestKind(i.link()).equals(kindFilter)) continue;
            if (!Logic.matches(i.name + " " + i.desc + " " + i.tags + " " + i.cat + " " + i.source + " " + i.url
                + " " + Logic.pinterestOwner(i.link()), query)) continue;
            out.add(i);
        }
        switch (sort) {
            case "Anciens d'abord": out.sort((a, b) -> Long.compare(a.added, b.added)); break;
            case "Nom A→Z": out.sort((a, b) -> a.name.compareToIgnoreCase(b.name)); break;
            case "Nom Z→A": out.sort((a, b) -> b.name.compareToIgnoreCase(a.name)); break;
            case "Plus gros d'abord": out.sort((a, b) -> Long.compare(fileSize(b), fileSize(a))); break;
            case "Plus petits d'abord": out.sort((a, b) -> Long.compare(fileSize(a), fileSize(b))); break;
            case "★ Favoris d'abord": out.sort((a, b) -> a.fav != b.fav ? (a.fav ? -1 : 1) : Long.compare(b.added, a.added)); break;
            case "Source A→Z": out.sort((a, b) -> Logic.sourceOf(a.link()).compareTo(Logic.sourceOf(b.link()))); break;
            default:
                if (filter.equals("↺ Récents")) out.sort((a, b) -> Long.compare(b.opened, a.opened));
                else out.sort((a, b) -> Long.compare(b.added, a.added));
        }
        return out;
    }
    long fileSize(Item i) {
        if (i.path.startsWith("LINK:")) return 0;
        File f = new File(i.path); return f.exists() ? f.length() : 0;
    }
    void renderList() {
        if (listHolder == null) return;
        LinearLayout saved = body; body = listHolder; body.removeAllViews();
        List<Item> list = visible();
        section(filter.toUpperCase(Locale.FRANCE) + " — " + list.size() + " ÉLÉMENT(S)");
        if (list.isEmpty()) {
            card(data.isEmpty() ? "Bibliothèque vide pour l'instant" : "Rien ici avec ce filtre / cette recherche",
                PIN ? "Partage une épingle depuis Pinterest vers cette app, colle un lien, importe des images/vidéos ou un JSON (format LeafMeme/LeafGIF accepté)."
                    : "Partage un fichier ou un lien depuis n'importe quelle app vers LeafRecovery, importe des fichiers ou un JSON, puis classe-les ici.",
                null, null);
        }
        int n = Math.min(shown, list.size());
        for (int k = 0; k < n; k++) itemCard(list.get(k));
        if (list.size() > n) card("Afficher plus", (list.size() - n) + " élément(s) restant(s) — liste paginée pour rester fluide.",
            "Afficher " + (calm ? 20 : 40) + " de plus", () -> { shown += calm ? 20 : 40; renderList(); });
        body = saved;
    }
    void itemCard(Item it) {
        LinearLayout c = column(); c.setPadding(dp(14), dp(12), dp(14), dp(12)); c.setBackground(shape(card(), 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); body.addView(c, lp);
        String type = it.type();
        c.addView(text((it.fav ? "★ " : "") + Logic.typeLabel(type) + "  " + it.name, 16, ink(), true));
        long sz = fileSize(it);
        String owner = Logic.pinterestOwner(it.link());
        String meta = it.cat + " • " + it.source
            + (PIN && it.path.startsWith("LINK:") ? " • " + Logic.pinterestKind(it.link()) : "")
            + (!owner.isEmpty() ? " • " + owner : "")
            + (sz > 0 ? " • " + Logic.humanSize(sz) : "")
            + (!it.path.startsWith("LINK:") && sz == 0 ? " • ⚠ fichier introuvable" : "");
        c.addView(text(meta, 12, muted(), false));
        if (!it.desc.isEmpty()) c.addView(text(it.desc.length() > 220 ? it.desc.substring(0, 220) + "…" : it.desc, 13, muted(), false));
        if (!it.tags.isEmpty()) c.addView(text("🏷 " + it.tags, 12, accent, false));
        ImageView thumb = new ImageView(this); thumb.setAdjustViewBounds(true); thumb.setMaxHeight(dp(260));
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2); tp.topMargin = dp(8);
        c.addView(thumb, tp);
        loadThumb(it, thumb);
        thumb.setOnClickListener(v -> openItem(it));
        LinearLayout row = new LinearLayout(this); row.setPadding(0, dp(8), 0, 0);
        String[][] btns = it.trash
            ? new String[][]{{"↩ Restaurer","restore"},{"✖ Supprimer","purge"}}
            : new String[][]{{"Ouvrir","open"},{it.fav ? "★" : "☆","fav"},{"✎ Modifier","edit"},{"➜ Envoyer","send"},{"🗑","trash"}};
        for (String[] b : btns) {
            TextView t = text(b[0], 13, accent, true); t.setGravity(Gravity.CENTER);
            t.setPadding(dp(4), dp(9), dp(4), dp(9)); t.setBackground(shape(bg(), 10));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.rightMargin = dp(6);
            row.addView(t, p);
            final String key = b[1];
            t.setOnClickListener(v -> itemAction(it, key));
        }
        c.addView(row);
        c.setOnClickListener(v -> openItem(it));
    }
    void itemAction(Item it, String key) {
        switch (key) {
            case "open": openItem(it); break;
            case "fav": it.fav = !it.fav; save(); build(); break;
            case "edit": editItem(it); break;
            case "send": sendMenu(it); break;
            case "trash": it.trash = true; save(); toast("Mis à la corbeille (restaurable)"); build(); break;
            case "restore": it.trash = false; save(); build(); break;
            case "purge":
                new AlertDialog.Builder(this).setMessage("Supprimer définitivement « " + it.name + " » ?"
                    + (it.path.startsWith("LINK:") ? "" : "\nLe fichier copié dans l'app sera effacé. L'original sur ton téléphone n'est pas touché."))
                    .setPositiveButton("Supprimer", (d, w) -> {
                        data.remove(it);
                        if (!it.path.startsWith("LINK:")) new File(it.path).delete();
                        save(); build();
                    }).setNegativeButton("Annuler", null).show();
                break;
        }
    }
    void randomItem() {
        List<Item> pool = new ArrayList<>();
        for (Item i : visible()) if (!i.trash) pool.add(i);
        if (pool.isEmpty()) { toast("Rien à tirer au hasard ici."); return; }
        openItem(pool.get(new Random().nextInt(pool.size())));
    }
    void openItem(Item it) {
        it.opened = System.currentTimeMillis(); save();
        String type = it.type();
        if (it.path.startsWith("LINK:")) {
            String link = it.link();
            LinearLayout box = column(); box.setPadding(dp(18), dp(8), dp(18), dp(8));
            box.addView(text(Logic.typeLabel(type) + " • " + it.cat + " • " + it.source, 13, muted(), false));
            if (!it.desc.isEmpty()) box.addView(text(it.desc, 14, ink(), false));
            if (!it.tags.isEmpty()) box.addView(text("🏷 " + it.tags, 13, accent, false));
            ImageView im = new ImageView(this); im.setAdjustViewBounds(true); im.setMaxHeight(dp(420));
            box.addView(im); loadThumb(it, im);
            ScrollView sv = new ScrollView(this); sv.addView(box);
            new AlertDialog.Builder(this).setTitle(it.name).setView(sv)
                .setPositiveButton(PIN ? "Ouvrir sur Pinterest / le web" : "Ouvrir le lien", (d, w) -> openUrl(link))
                .setNeutralButton("Modifier", (d, w) -> editItem(it))
                .setNegativeButton("Fermer", null).show();
            return;
        }
        File f = new File(it.path);
        if (!f.exists()) { toast("Fichier introuvable dans l'app."); return; }
        if (type.equals("image") || type.equals("gif")) {
            ImageView im = new ImageView(this); im.setAdjustViewBounds(true);
            Bitmap bmp = decodeSampled(f.getAbsolutePath(), 1400);
            if (bmp != null) im.setImageBitmap(bmp);
            new AlertDialog.Builder(this).setTitle(it.name).setView(im)
                .setPositiveButton("Partager", (d, w) -> shareItem(it, null))
                .setNegativeButton("Fermer", null).show();
        } else if (type.equals("video")) {
            VideoView vv = new VideoView(this); vv.setVideoPath(f.getAbsolutePath());
            MediaController mc = new MediaController(this); mc.setAnchorView(vv); vv.setMediaController(mc);
            new AlertDialog.Builder(this).setTitle(it.name).setView(vv)
                .setPositiveButton("Fermer", (d, w) -> vv.stopPlayback()).show();
            vv.start();
        } else {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(ShareProvider.uriFor(AUTHORITY, f), it.mime.isEmpty() ? "*/*" : it.mime);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(i);
            } catch (Exception e) { toast("Aucune application pour ouvrir ce fichier. Utilise Envoyer > Partager."); }
        }
    }
    void openUrl(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { toast("Aucun navigateur disponible."); }
    }
    void editItem(Item it) {
        LinearLayout box = column(); box.setPadding(dp(18), dp(8), dp(18), dp(8));
        EditText name = dialogField(box, "Titre", it.name);
        EditText desc = dialogField(box, "Description / note", it.desc);
        EditText tags = dialogField(box, "Étiquettes (séparées par des virgules)", it.tags);
        box.addView(text("Catégorie : " + it.cat, 13, muted(), true));
        Spinner sp = new Spinner(this);
        sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, cats));
        sp.setSelection(Math.max(0, cats.indexOf(it.cat))); box.addView(sp);
        ScrollView sv = new ScrollView(this); sv.addView(box);
        new AlertDialog.Builder(this).setTitle("Modifier").setView(sv)
            .setPositiveButton("Enregistrer", (d, w) -> {
                if (!name.getText().toString().trim().isEmpty()) it.name = name.getText().toString().trim();
                it.desc = desc.getText().toString(); it.tags = tags.getText().toString();
                if (sp.getSelectedItem() != null) it.cat = sp.getSelectedItem().toString();
                save(); build();
            }).setNegativeButton("Annuler", null).show();
    }
    EditText dialogField(LinearLayout box, String hint, String value) {
        EditText e = new EditText(this); e.setHint(hint); e.setText(value); box.addView(e); return e;
    }

    // ---------- miniatures (échantillonnées, arrière-plan, cache borné) ----------
    Bitmap decodeSampled(String path, int maxDim) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > maxDim) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, o2);
        } catch (Exception e) { return null; }
    }
    void loadThumb(Item it, ImageView target) {
        if (calm) { target.setVisibility(View.GONE); return; }
        String key = it.path + "|" + it.mediaUrl;
        target.setTag(key);
        Bitmap cached = thumbCache.get(key);
        if (cached != null) { target.setImageBitmap(cached); return; }
        target.setVisibility(View.GONE);
        thumbPool.execute(() -> {
            Bitmap bmp = null;
            try {
                if (!it.path.startsWith("LINK:") && it.type().equals("image")) bmp = decodeSampled(it.path, 640);
                else if (!it.path.startsWith("LINK:") && it.type().equals("video")) {
                    MediaMetadataRetriever r = new MediaMetadataRetriever();
                    r.setDataSource(it.path);
                    bmp = r.getFrameAtTime(1000000);
                    r.release();
                } else if (!it.mediaUrl.isEmpty() && (it.type().equals("image") || it.type().equals("gif"))) {
                    HttpURLConnection conn = (HttpURLConnection) new URL(it.mediaUrl).openConnection();
                    conn.setConnectTimeout(6000); conn.setReadTimeout(8000);
                    conn.setRequestProperty("User-Agent", "LeafRecovery/1.0 (Android)");
                    try (InputStream in = conn.getInputStream()) {
                        byte[] bytes = readAll(in, 3 * 1024 * 1024);
                        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
                        int sample = 1;
                        while (Math.max(o.outWidth, o.outHeight) / sample > 640) sample *= 2;
                        BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = sample;
                        bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o2);
                    }
                }
            } catch (Exception ignored) {}
            if (bmp != null) {
                final Bitmap b = bmp;
                main.post(() -> {
                    thumbCache.put(key, b);
                    if (key.equals(target.getTag())) { target.setImageBitmap(b); target.setVisibility(View.VISIBLE); }
                });
            }
        });
    }
    byte[] readAll(InputStream in, int max) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); if (out.size() > max) break; }
        return out.toByteArray();
    }

    // ---------- réception / import ----------
    void receive(Intent i) {
        if (i == null) return;
        String a = i.getAction();
        if (Intent.ACTION_SEND.equals(a)) {
            Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) copyAsync(Collections.singletonList(u), "Partagé depuis Android");
            else {
                CharSequence t = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
                if (t != null && t.toString().contains("http")) addLink(t.toString(), null);
            }
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(a)) {
            ArrayList<Uri> us = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (us != null && !us.isEmpty()) copyAsync(us, "Partage groupé");
        } else if (Intent.ACTION_VIEW.equals(a) && i.getData() != null) {
            addLink(i.getData().toString(), null);
        }
    }
    void pickFiles() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        if (PIN) i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(i, 9);
    }
    void pickJson() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "text/*"});
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(i, 10);
    }
    @Override protected void onActivityResult(int r, int c, Intent d) {
        super.onActivityResult(r, c, d);
        if (c != RESULT_OK || d == null) return;
        if (r == 9) {
            List<Uri> uris = new ArrayList<>();
            if (d.getClipData() != null)
                for (int k = 0; k < d.getClipData().getItemCount(); k++) uris.add(d.getClipData().getItemAt(k).getUri());
            else if (d.getData() != null) uris.add(d.getData());
            if (!uris.isEmpty()) copyAsync(uris, "Import local");
        } else if (r == 10) {
            List<Uri> uris = new ArrayList<>();
            if (d.getClipData() != null)
                for (int k = 0; k < d.getClipData().getItemCount(); k++) uris.add(d.getClipData().getItemAt(k).getUri());
            else if (d.getData() != null) uris.add(d.getData());
            if (uris.isEmpty()) return;
            new Thread(() -> {
                int total = 0, bad = 0;
                for (Uri u : uris) {
                    try {
                        String json = new String(readAll(getContentResolver().openInputStream(u), 32 * 1024 * 1024), "UTF-8");
                        total += importExchange(json);
                    } catch (Exception e) { bad++; }
                }
                final int t = total, b = bad;
                main.post(() -> { toast(t + " élément(s) importé(s) des JSON, doublons ignorés"
                    + (b > 0 ? " • " + b + " fichier(s) non reconnu(s)" : "") + " ✓"); build(); });
            }).start();
        } else if (r == 11 && d.getData() != null) {
            try (OutputStream out = getContentResolver().openOutputStream(d.getData())) {
                out.write(pendingExport.getBytes("UTF-8")); toast("Exporté ✓");
            } catch (Exception e) { toast("Échec de l'export."); }
        }
    }
    void copyAsync(List<Uri> uris, String src) {
        toast("Import en cours…");
        new Thread(() -> {
            int ok = 0, fail = 0;
            for (Uri u : uris) { if (copyOne(u, src)) ok++; else fail++; }
            final int okF = ok, failF = fail;
            main.post(() -> {
                save(); build();
                toast(okF + " fichier(s) copié(s) dans " + (PIN ? "LeafPinterestRecovery" : "LeafRecovery")
                    + (failF > 0 ? " • " + failF + " échec(s)" : "") + " — originaux intacts");
            });
        }).start();
    }
    boolean copyOne(Uri u, String src) {
        try {
            String mime = getContentResolver().getType(u);
            if (mime == null) mime = "application/octet-stream";
            String name = null;
            try (Cursor c = getContentResolver().query(u, null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int x = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (x >= 0) name = c.getString(x);
                }
            }
            if (name == null || name.isEmpty()) name = "fichier-" + System.currentTimeMillis();
            File f = new File(store, System.currentTimeMillis() + "_" + name.replaceAll("[^a-zA-Z0-9._-]", "_"));
            try (InputStream in = getContentResolver().openInputStream(u);
                 OutputStream out = new FileOutputStream(f)) {
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            String type = Logic.typeOf(mime, name);
            String cat = cats.contains("À classer") ? "À classer" : cats.get(0);
            if (PIN && type.equals("video") && cats.contains("Vidéos")) cat = "Vidéos";
            if (PIN && type.equals("image") && cats.contains("Images")) cat = "Images";
            Item it = new Item(f.getAbsolutePath(), name, mime, src, cat, "", "");
            it.added = System.currentTimeMillis();
            synchronized (data) { data.add(it); }
            return true;
        } catch (Exception e) { return false; }
    }
    void addLinkDialog() {
        LinearLayout box = column(); box.setPadding(dp(18), dp(8), dp(18), dp(8));
        EditText url = dialogField(box, PIN ? "Lien(s) Pinterest — plusieurs acceptés, un par ligne" : "Lien(s) à récupérer — plusieurs acceptés", "");
        url.setSingleLine(false); url.setMinLines(2);
        EditText title = dialogField(box, "Titre (facultatif)", "");
        new AlertDialog.Builder(this).setTitle("Ajouter un lien").setView(box)
            .setPositiveButton("Ajouter", (d, w) -> {
                List<String> urls = Logic.extractUrls(url.getText().toString());
                if (urls.isEmpty()) { toast("Colle un lien complet commençant par https://"); return; }
                for (String u : urls) addLink(u, urls.size() == 1 ? title.getText().toString().trim() : null);
                if (urls.size() > 1) toast(urls.size() + " liens traités (doublons ignorés) ✓");
            }).setNegativeButton("Annuler", null).show();
    }
    void addLink(String raw, String title) {
        String url = raw.trim();
        int h = url.indexOf("http"); if (h > 0) url = url.substring(h);
        url = url.split("\\s+")[0];
        for (Item i : data) if (i.path.startsWith("LINK:") && i.link().equals(url)) {
            toast("Ce lien est déjà dans ta bibliothèque."); return;
        }
        String source = Logic.sourceOf(url);
        String cat = cats.contains("À classer") ? "À classer" : cats.get(0);
        Item it = new Item("LINK:" + enc(url),
            title != null && !title.isEmpty() ? title : Logic.titleFromUrl(url),
            "text/plain", PIN ? "Lien Pinterest partagé" : "Lien partagé (" + source + ")", cat, "", url);
        it.added = System.currentTimeMillis();
        data.add(it); save(); build();
        toast("Lien classé dans « " + cat + " »" + (PIN ? " (" + Logic.pinterestKind(url) + ")" : " — destination conseillée : " + Logic.suggestedLeaf(source, "lien")));
    }
    int importExchange(String json) throws Exception {
        List<Logic.ExchangeItem> items = Logic.parseExchange(json);
        Set<String> seen = new HashSet<>();
        for (Item i : data) {
            if (!i.mediaUrl.isEmpty()) seen.add(i.mediaUrl);
            if (!i.url.isEmpty()) seen.add(i.url + "|" + i.name);
            if (i.path.startsWith("LINK:")) seen.add(i.link());
        }
        int added = 0;
        for (Logic.ExchangeItem e : items) {
            String key = !e.mediaUrl.isEmpty() ? e.mediaUrl : e.sourceUrl;
            if (!key.isEmpty() && seen.contains(key)) continue;
            if (!e.sourceUrl.isEmpty() && seen.contains(e.sourceUrl + "|" + e.title)) continue;
            String cat = !e.category.isEmpty() ? e.category : "À classer";
            if (!cats.contains(cat)) cats.add(cat);
            String link = !e.sourceUrl.isEmpty() ? e.sourceUrl : e.mediaUrl;
            String mime = e.type.equals("image") ? "image/jpeg" : e.type.equals("gif") ? "image/gif"
                : e.type.equals("video") ? "video/mp4" : "text/plain";
            Item it = new Item("LINK:" + enc(link), e.title, mime,
                "Import JSON (" + Logic.sourceOf(link) + ")", cat, e.description, e.sourceUrl);
            it.mediaUrl = e.mediaUrl; it.tags = e.tags; it.added = System.currentTimeMillis();
            data.add(it); seen.add(key); added++;
        }
        save();
        return added;
    }

    // ---------- catégories ----------
    void manageCats() {
        EditText input = new EditText(this); input.setHint(PIN ? "Nom du nouveau tableau / catégorie" : "Nom de la nouvelle catégorie");
        new AlertDialog.Builder(this).setTitle(PIN ? "Tableaux / catégories" : "Catégories").setView(input)
            .setPositiveButton("Créer", (d, w) -> {
                String n = input.getText().toString().trim();
                if (!n.isEmpty() && !cats.contains(n)) { cats.add(n); save(); build(); }
            })
            .setNeutralButton("Renommer / supprimer", (d, w) -> categoryActions())
            .setNegativeButton("Fermer", null).show();
    }
    void categoryActions() {
        String[] a = cats.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Choisir une catégorie").setItems(a, (d, w) -> {
            String old = a[w];
            EditText e = new EditText(this); e.setText(old);
            new AlertDialog.Builder(this).setTitle(old + " (" + countIn(old) + " élément(s))").setView(e)
                .setPositiveButton("Renommer", (x, y) -> {
                    String n = e.getText().toString().trim();
                    if (!n.isEmpty() && !cats.contains(n)) {
                        for (Item it : data) if (it.cat.equals(old)) it.cat = n;
                        cats.set(w, n); if (filter.equals(old)) filter = n;
                        save(); build();
                    }
                })
                .setNegativeButton("Supprimer", (x, y) -> new AlertDialog.Builder(this)
                    .setMessage("Supprimer « " + old + " » ? Les contenus iront dans « À classer », rien n'est effacé.")
                    .setPositiveButton("Oui", (z, k) -> {
                        cats.remove(old);
                        if (!cats.contains("À classer")) cats.add(0, "À classer");
                        for (Item it : data) if (it.cat.equals(old)) it.cat = "À classer";
                        save(); build();
                    }).setNegativeButton("Annuler", null).show())
                .show();
        }).show();
    }

    // ---------- envoi / export ----------
    void sendMenu(Item it) {
        String type = it.type();
        List<String[]> dests = new ArrayList<>();
        if (!PIN) {
            dests.add(new String[]{"LeafPinterestRecovery", "com.leaf.pinterestrecovery"});
            dests.add(new String[]{"LeafInstagramRecovery", "com.leafvibe.leafinstagramrecovery"});
            dests.add(new String[]{"LeafMeme (images)", "com.leafvibe.leafmeme"});
            dests.add(new String[]{"LeafGIF (vidéos/GIF)", "com.leafvibe.leafgif"});
        } else {
            dests.add(new String[]{"LeafRecovery", "com.leaf.recovery"});
            dests.add(new String[]{"LeafMeme (images)", "com.leafvibe.leafmeme"});
            dests.add(new String[]{"LeafGIF (vidéos/GIF)", "com.leafvibe.leafgif"});
        }
        dests.add(new String[]{"Partager vers une autre application…", ""});
        String[] labels = new String[dests.size()];
        for (int i = 0; i < dests.size(); i++) labels[i] = dests.get(i)[0];
        new AlertDialog.Builder(this)
            .setTitle("Envoyer « " + it.name + " »")
            .setMessage("Destination conseillée : " + Logic.suggestedLeaf(Logic.sourceOf(it.link()), type)
                + "\nSi l'app destinataire n'accepte pas le partage direct, utilise l'export JSON (format LeafMeme/LeafGIF).")
            .setItems(labels, (d, w) -> shareItem(it, dests.get(w)[1].isEmpty() ? null : dests.get(w)[1]))
            .setNegativeButton("Annuler", null).show();
    }
    void shareItem(Item it, String pkg) {
        try {
            Intent s = new Intent(Intent.ACTION_SEND);
            if (pkg != null) s.setPackage(pkg);
            if (it.path.startsWith("LINK:")) {
                s.setType("text/plain");
                s.putExtra(Intent.EXTRA_TEXT, it.link());
                s.putExtra(Intent.EXTRA_SUBJECT, it.name);
            } else {
                s.setType(it.mime.isEmpty() ? "*/*" : it.mime);
                s.putExtra(Intent.EXTRA_STREAM, ShareProvider.uriFor(AUTHORITY, new File(it.path)));
                s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
            startActivity(pkg != null ? s : Intent.createChooser(s, "Partager"));
        } catch (Exception e) {
            toast("Application destinataire absente ou partage refusé. Essaie « Partager vers une autre application » ou l'export JSON.");
        }
    }
    String pendingExport = "";
    void exportMenu() {
        String[] labels = PIN
            ? new String[]{"Bibliothèque complète (JSON réimportable ici)",
                "Images → JSON pour LeafMeme", "Vidéos/GIF → JSON pour LeafGIF", "Favoris seulement (JSON)",
                "Sélection affichée (filtre + recherche actuels)"}
            : new String[]{"Bibliothèque complète (JSON réimportable ici)",
                "Images → JSON pour LeafMeme", "Vidéos/GIF → JSON pour LeafGIF",
                "Liens Pinterest → JSON pour LeafPinterestRecovery", "Favoris seulement (JSON)",
                "Sélection affichée (filtre + recherche actuels)"};
        new AlertDialog.Builder(this).setTitle("Exporter").setItems(labels, (d, w) -> {
            try {
                List<Logic.ExchangeItem> items = new ArrayList<>();
                String fileName;
                if (w == 0) { items = toExchange(i -> !i.trash); fileName = "LeafPinterestRecovery-bibliotheque.json"; }
                else if (w == 1) { items = toExchange(i -> !i.trash && i.type().equals("image")); fileName = "LeafPinterestRecovery-images-pour-LeafMeme.json"; }
                else if (w == 2) { items = toExchange(i -> !i.trash && (i.type().equals("video") || i.type().equals("gif"))); fileName = "LeafPinterestRecovery-videos-pour-LeafGIF.json"; }
                else if (!PIN && w == 3) { items = toExchange(i -> !i.trash && Logic.sourceOf(i.link()).equals("Pinterest")); fileName = "LeafRecovery-pinterest.json"; }
                else if (w == labels.length - 1) { java.util.Set<Item> sel = new java.util.HashSet<>(visible());
                    items = toExchange(i -> sel.contains(i)); fileName = "LeafPinterestRecovery-selection.json"; }
                else { items = toExchange(i -> !i.trash && i.fav); fileName = "LeafPinterestRecovery-favoris.json"; }
                if (items.isEmpty()) { toast("Rien à exporter dans cette sélection."); return; }
                pendingExport = Logic.exchangeJson("LeafPinterestRecovery", items).toString(2);
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE, fileName);
                toast(items.size() + " élément(s) à exporter");
                startActivityForResult(i, 11);
            } catch (Exception e) { toast("Export impossible : " + e.getMessage()); }
        }).setNegativeButton("Annuler", null).show();
    }
    List<Logic.ExchangeItem> toExchange(java.util.function.Predicate<Item> keep) {
        List<Logic.ExchangeItem> out = new ArrayList<>();
        for (Item i : data) {
            if (!keep.test(i)) continue;
            Logic.ExchangeItem e = new Logic.ExchangeItem();
            e.id = "leaf-" + Math.abs((i.path + i.name).hashCode());
            e.type = i.type(); e.title = i.name; e.description = i.desc;
            e.category = i.cat; e.board = i.cat; e.tags = i.tags;
            e.sourceUrl = i.path.startsWith("LINK:") ? i.link() : i.url;
            e.mediaUrl = i.mediaUrl;
            out.add(e);
        }
        return out;
    }

    // ---------- actions groupées sur la sélection affichée ----------
    void bulkMenu() {
        List<Item> sel = visible();
        if (sel.isEmpty()) { toast("Rien dans la sélection affichée."); return; }
        String[] labels = {"Classer la sélection (" + sel.size() + ") dans une catégorie…",
            "★ Mettre la sélection en favoris", "Retirer la sélection des favoris",
            "Mettre la sélection à la corbeille (restaurable)",
            "⧉ Doublons exacts : garder le 1er, corbeille pour les autres",
            "🗑 Vider la corbeille définitivement…", "↩ Tout restaurer depuis la corbeille"};
        new AlertDialog.Builder(this).setTitle("Actions groupées — " + filter)
            .setItems(labels, (d, w) -> {
                switch (w) {
                    case 0: {
                        String[] cs = cats.toArray(new String[0]);
                        new AlertDialog.Builder(this).setTitle("Classer " + sel.size() + " élément(s) dans…")
                            .setItems(cs, (x, y) -> { for (Item i : sel) i.cat = cs[y]; save(); build();
                                toast(sel.size() + " élément(s) classé(s) dans « " + cs[y] + " » ✓"); }).show();
                        break; }
                    case 1: for (Item i : sel) i.fav = true; save(); build(); break;
                    case 2: for (Item i : sel) i.fav = false; save(); build(); break;
                    case 3: confirm("Mettre " + sel.size() + " élément(s) à la corbeille ? Restaurable à tout moment.",
                        () -> { for (Item i : sel) i.trash = true; save(); build(); }); break;
                    case 4: dedupeExact(); break;
                    case 5: {
                        int n = 0; for (Item i : data) if (i.trash) n++;
                        if (n == 0) { toast("Corbeille déjà vide."); break; }
                        confirm("Supprimer définitivement les " + n + " élément(s) de la corbeille ? "
                            + "Les copies dans l'app seront effacées, les originaux sur ton téléphone ne sont pas touchés.",
                            () -> {
                                List<Item> gone = new ArrayList<>();
                                for (Item i : data) if (i.trash) gone.add(i);
                                for (Item i : gone) { data.remove(i);
                                    if (!i.path.startsWith("LINK:")) new File(i.path).delete(); }
                                save(); build(); toast(gone.size() + " élément(s) supprimé(s) définitivement.");
                            });
                        break; }
                    case 6: { int n = 0; for (Item i : data) if (i.trash) { i.trash = false; n++; }
                        save(); build(); toast(n + " élément(s) restauré(s) ✓"); break; }
                }
            }).setNegativeButton("Annuler", null).show();
    }
    void confirm(String msg, Runnable run) {
        new AlertDialog.Builder(this).setMessage(msg)
            .setPositiveButton("Oui", (d, w) -> run.run())
            .setNegativeButton("Annuler", null).show();
    }
    void dedupeExact() {
        Set<String> seen = new HashSet<>(); int moved = 0;
        for (Item i : data) {
            if (i.trash) continue;
            String key = Logic.duplicateKey(i.path.startsWith("LINK:") ? i.link() : "", i.name, fileSize(i));
            if (seen.contains(key)) { i.trash = true; moved++; } else seen.add(key);
        }
        if (moved == 0) { toast("Aucun doublon exact trouvé ✓"); return; }
        save(); build();
        toast(moved + " doublon(s) exact(s) mis à la corbeille (restaurables) ✓");
    }
    void autoClassify() {
        Map<Item, String> plan = new LinkedHashMap<>();
        for (Item i : data) {
            if (i.trash || !i.cat.equals("À classer")) continue;
            String c = Logic.autoCategory(i.name + " " + i.desc + " " + i.tags);
            if (!c.isEmpty()) plan.put(i, c);
        }
        if (plan.isEmpty()) { toast("Aucune proposition pour les éléments à classer."); return; }
        StringBuilder sb = new StringBuilder();
        Map<String, Integer> byCat = new TreeMap<>();
        for (String c : plan.values()) byCat.put(c, byCat.containsKey(c) ? byCat.get(c) + 1 : 1);
        for (Map.Entry<String, Integer> e : byCat.entrySet())
            sb.append("• ").append(e.getKey()).append(" : ").append(e.getValue()).append("\n");
        new AlertDialog.Builder(this).setTitle("Auto-classement proposé (" + plan.size() + ")")
            .setMessage(sb + "\nLes catégories manquantes seront créées. Rien d'autre ne bouge.")
            .setPositiveButton("Appliquer", (d, w) -> {
                for (Map.Entry<Item, String> e : plan.entrySet()) {
                    if (!cats.contains(e.getValue())) cats.add(e.getValue());
                    e.getKey().cat = e.getValue();
                }
                save(); build(); toast(plan.size() + " élément(s) classé(s) ✓");
            }).setNegativeButton("Annuler", null).show();
    }
    void shareReport() {
        StringBuilder sb = new StringBuilder();
        sb.append(PIN ? "LeafPinterestRecovery" : "LeafRecovery").append(" — rapport de bibliothèque\n");
        sb.append(statsLine()).append("\n\nPar catégorie :\n");
        for (String c : cats) sb.append("• ").append(c).append(" : ").append(countIn(c)).append("\n");
        sb.append("\nPar source :\n");
        for (String src : Logic.SOURCES) {
            int n = 0; for (Item i : data) if (!i.trash && Logic.sourceOf(i.link()).equals(src)) n++;
            if (n > 0) sb.append("• ").append(src).append(" : ").append(n).append("\n");
        }
        if (PIN) {
            Map<String, Integer> owners = new TreeMap<>();
            for (Item i : data) { if (i.trash) continue; String o = Logic.pinterestOwner(i.link());
                if (!o.isEmpty()) owners.put(o, owners.containsKey(o) ? owners.get(o) + 1 : 1); }
            if (!owners.isEmpty()) { sb.append("\nProfils / tableaux Pinterest :\n");
                for (Map.Entry<String, Integer> e : owners.entrySet())
                    sb.append("• ").append(e.getKey()).append(" : ").append(e.getValue()).append("\n"); }
        }
        sb.append("\n").append(healthLine());
        Intent i = new Intent(Intent.ACTION_SEND); i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, sb.toString());
        try { startActivity(Intent.createChooser(i, "Partager le rapport")); }
        catch (Exception e) { toast("Aucune application de partage."); }
    }

    // ---------- outils / réglages / fiches ----------
    void toolsSection() {
        section("OUTILS, RÉGLAGES ET AIDE");
        if (PIN) {
            card("🔎 Recherche Pinterest (site officiel)", "Chercher sur Pinterest dans le navigateur, puis partager l'épingle vers cette app pour la classer ici. Aucun scraping, aucun téléchargement contourné.",
                "Chercher", this::externalSearch);
            card("📌 Comment remplir ta bibliothèque", "1. Dans Pinterest : Partager > LeafPinterestRecovery.\n2. Ou colle un lien d'épingle/tableau avec le bouton Lien.\n3. Ou importe des images/vidéos et des JSON (LeafMeme/LeafGIF compris).\n4. Classe par tableaux, favoris, étiquettes ; exporte les images vers LeafMeme et les vidéos vers LeafGIF en JSON.",
                null, null);
            card("🎁 Pack d'exemple Leaf (images + vidéos libres)", "16 éléments réels Wikimedia Commons au format d'échange Leaf, pour tester tri, favoris et exports. Connexion nécessaire pour les aperçus.",
                "Importer le pack d'exemple", this::importStarterPack);
        } else {
            card("🧭 À quoi sert LeafRecovery ?", "Le sas générique : tout fichier ou lien partagé depuis n'importe quelle app arrive ici, se classe, puis repart vers le Leaf spécialisé (Pinterest, Instagram, YouTube, Meme, GIF) ou reste rangé ici. Les bibliothèques spécialisées gardent leur territoire.",
                null, null);
            card("🆘 Fiche récupération — fichier supprimé", "1. Arrêter d'écrire sur le support concerné.\n2. Vérifier corbeille, corbeilles cloud, sauvegardes.\n3. Récupérer avec un outil reconnu vers un AUTRE support.\n4. Carte mémoire : la retirer et la lire depuis un PC.\n5. Ensuite : importer ici et classer pour ne plus le perdre.",
                null, null);
            card("🔎 Chercher sur le web", "Recherche web générique, puis partage du lien ou du fichier vers LeafRecovery.",
                "Chercher", this::externalSearch);
        }
        card("🌙 Mode calme " + (calm ? "activé" : "désactivé"),
            "Pages de 20, miniatures désactivées : affichage léger, défilement rapide, moins de données.",
            "Basculer", () -> { calm = !calm; ui.edit().putBoolean("calm", calm).apply();
                shown = calm ? 20 : 40; build(); });
        card("🪄 Auto-classer les « À classer »",
            "Propose une catégorie d'après les mots du titre (recettes, maison, mode, animaux…). Rien n'est déplacé sans ton accord.",
            "Analyser et proposer", this::autoClassify);
        card("📋 Rapport de bibliothèque", "Résumé partageable : compteurs par type, catégorie, source"
            + (PIN ? ", profil/tableau Pinterest" : "") + ", taille locale, corbeille.",
            "Partager le rapport", this::shareReport);
        card("🧹 Santé de la bibliothèque", healthLine(), "Vérifier doublons et fichiers manquants", this::healthCheck);
        card("🗂 Catégories idées à ajouter", "Ajoute d'un toucher les catégories manquantes, sans toucher à ton rangement.",
            "Ajouter les catégories idées", () -> {
                int added = 0;
                for (String c : new String[]{"Images","Vidéos","Maison","Recettes","DIY","Animaux","Humour","Fonds d'écran","Tatouages"}) if (!cats.contains(c)) { cats.add(c); added++; }
                save(); toast(added + " catégorie(s) ajoutée(s)"); build();
            });
        card("🎨 Thème " + (dark ? "sombre" : "clair"), "Toucher pour basculer clair / sombre.", "Basculer", () -> {
            dark = !dark; ui.edit().putBoolean("dark", dark).apply(); build(); });
        List<String> accentLabels = new ArrayList<>();
        for (int i = 0; i < ACCENTS.length; i++) accentLabels.add((ACCENTS[i] == accent ? "● " : "○ ") + ACCENT_NAMES[i]);
        chipRow(accentLabels, null, label -> {
            for (int i = 0; i < accentLabels.size(); i++)
                if (accentLabels.get(i).equals(label)) accent = ACCENTS[i];
            ui.edit().putInt("accent", accent).apply(); build();
        });
        chipRow(Arrays.asList("Texte normal","Texte grand","Texte très grand"),
            textScale == 0 ? "Texte normal" : textScale == 2 ? "Texte grand" : "Texte très grand", n -> {
                textScale = n.equals("Texte normal") ? 0 : n.equals("Texte grand") ? 2 : 4;
                ui.edit().putInt("textScale", textScale).apply(); build();
            });
        String crash = ui.getString("crash", "");
        card(crash.isEmpty() ? "Journal de crash : aucun arrêt noté ✓" : "Journal de crash : arrêt noté",
            crash.isEmpty() ? "Si l'app se ferme un jour sans raison, le détail apparaîtra ici."
                : firstLines(crash, 6),
            crash.isEmpty() ? null : "Partager le journal", () -> {
                Intent i = new Intent(Intent.ACTION_SEND); i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, "LeafPinterestRecovery journal de crash\n" + crash);
                startActivity(Intent.createChooser(i, "Partager le journal"));
            });
        card("LeafPinterestRecovery 0.4.0", statsLine() + "\nDonnées locales uniquement. Fichiers originaux jamais modifiés : l'app travaille sur ses copies. Limites : pas de synchronisation de compte, pas de téléchargement direct depuis les plateformes — partage, liens, fichiers et JSON choisis par toi.",
            null, null);
    }
    String healthLine() {
        int missing = 0; Map<String, Integer> byKey = new HashMap<>(); int dup = 0;
        for (Item i : data) {
            if (i.trash) continue;
            if (!i.path.startsWith("LINK:") && !new File(i.path).exists()) missing++;
            String key = i.path.startsWith("LINK:") ? i.link() : i.name + "|" + (new File(i.path).exists() ? new File(i.path).length() : -1);
            int n = byKey.containsKey(key) ? byKey.get(key) + 1 : 1;
            byKey.put(key, n); if (n == 2) dup++;
        }
        return dup + " groupe(s) de doublons possibles • " + missing + " fichier(s) manquant(s) dans l'app • "
            + countIn("À classer") + " à classer.";
    }
    void healthCheck() {
        StringBuilder sb = new StringBuilder(healthLine()).append("\n\n");
        Map<String, List<Item>> byKey = new LinkedHashMap<>();
        for (Item i : data) {
            if (i.trash) continue;
            String key = i.path.startsWith("LINK:") ? i.link() : i.name;
            if (!byKey.containsKey(key)) byKey.put(key, new ArrayList<>());
            byKey.get(key).add(i);
            if (!i.path.startsWith("LINK:") && !new File(i.path).exists())
                sb.append("⚠ Manquant : ").append(i.name).append("\n");
        }
        for (Map.Entry<String, List<Item>> e : byKey.entrySet())
            if (e.getValue().size() > 1) sb.append("⧉ Doublon possible ×").append(e.getValue().size())
                .append(" : ").append(e.getValue().get(0).name).append("\n");
        sb.append("\nRien n'est supprimé automatiquement : utilise la corbeille de chaque élément.");
        new AlertDialog.Builder(this).setTitle("Santé de la bibliothèque").setMessage(sb.toString())
            .setPositiveButton("OK", null).show();
    }
    void externalSearch() {
        EditText q = new EditText(this); q.setSingleLine(true);
        q.setHint(PIN ? "Rechercher sur Pinterest" : "Rechercher sur le web");
        new AlertDialog.Builder(this).setTitle(PIN ? "Recherche Pinterest" : "Recherche web").setView(q)
            .setPositiveButton("Rechercher", (d, w) -> {
                String term = q.getText().toString().trim();
                if (term.isEmpty()) return;
                try {
                    String e = URLEncoder.encode(term, "UTF-8");
                    openUrl(PIN ? "https://www.pinterest.com/search/pins/?q=" + e
                                : "https://www.google.com/search?q=" + e);
                } catch (Exception ex) { toast("Ouverture impossible."); }
            }).setNegativeButton("Annuler", null).show();
    }
    void importStarterPack() {
        new Thread(() -> {
            try {
                String json = new String(readAll(getAssets().open("starter-pack.json"), 4 * 1024 * 1024), "UTF-8");
                int added = importExchange(json);
                main.post(() -> { toast(added + " élément(s) du pack d'exemple importé(s) ✓"); build(); });
            } catch (Exception e) {
                main.post(() -> toast("Pack d'exemple indisponible : " + e.getMessage()));
            }
        }).start();
    }
}
