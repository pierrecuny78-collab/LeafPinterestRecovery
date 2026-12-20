package com.leaf.pinterestrecovery;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;
public class LogicTest {
    @Test public void typeClassification() {
        assertEquals("image", Logic.typeOf("image/jpeg", "photo.jpg"));
        assertEquals("gif", Logic.typeOf("image/gif", "anim.gif"));
        assertEquals("video", Logic.typeOf("", "https://x.test/v.mp4?token=1"));
        assertEquals("audio", Logic.typeOf("audio/mpeg", "son.mp3"));
        assertEquals("document", Logic.typeOf("application/pdf", "doc.pdf"));
        assertEquals("lien", Logic.typeOf("text/plain", "https://example.com/page"));
    }
    @Test public void sourceAndPinterestKind() {
        assertEquals("Pinterest", Logic.sourceOf("https://www.pinterest.fr/pin/123/"));
        assertEquals("épingle Pinterest", Logic.pinterestKind("https://www.pinterest.fr/pin/123/"));
        assertEquals("tableau Pinterest", Logic.pinterestKind("https://www.pinterest.fr/pierre/deco/"));
        assertEquals("profil Pinterest", Logic.pinterestKind("https://www.pinterest.fr/pierre/"));
        assertEquals("lien court Pinterest", Logic.pinterestKind("https://pin.it/abc"));
        assertEquals("Instagram", Logic.sourceOf("https://www.instagram.com/reel/x/"));
        assertEquals("LeafPinterestRecovery", Logic.suggestedLeaf("Pinterest", "image"));
        assertEquals("LeafGIF", Logic.suggestedLeaf("Web", "video"));
    }
    @Test public void exchangeRoundTrip() throws Exception {
        String json = "{\"format\":\"leaf-pinterest-exchange\",\"version\":1,\"items\":["
            + "{\"id\":\"a\",\"type\":\"image\",\"title\":\"Chat\",\"description\":\"d\","
            + "\"category\":\"Chats\",\"board\":\"B\",\"sourceUrl\":\"https://www.pinterest.fr/pin/1/\","
            + "\"mediaUrl\":\"https://img.test/chat.jpg\",\"tags\":\"chat\"}]}";
        List<Logic.ExchangeItem> items = Logic.parseExchange(json);
        assertEquals(1, items.size());
        assertEquals("Chat", items.get(0).title);
        assertEquals("Chats", items.get(0).category);
        String out = Logic.exchangeJson("Test", items).toString();
        List<Logic.ExchangeItem> again = Logic.parseExchange(out);
        assertEquals(1, again.size());
        assertEquals("https://img.test/chat.jpg", again.get(0).mediaUrl);
    }
    @Test public void genericJsonVariants() throws Exception {
        List<Logic.ExchangeItem> a = Logic.parseExchange(
            "[{\"name\":\"Vid\",\"url\":\"https://x.test/a.mp4\",\"board\":\"Films\"}]");
        assertEquals(1, a.size());
        assertEquals("video", a.get(0).type);
        assertEquals("Films", a.get(0).category);
    }
    @Test public void searchAndSize() {
        assertTrue(Logic.matches("Décoration salon", "decoration"));
        assertFalse(Logic.matches("Décoration", "cuisine"));
        assertEquals("1,5 Mo", Logic.humanSize(1572864));
    }
    @Test public void v2Helpers() {
        assertEquals(2, Logic.extractUrls("voir https://a.test/x, puis https://b.test/y.").size());
        assertEquals("pierre / deco salon",
            Logic.pinterestOwner("https://www.pinterest.fr/pierre/deco-salon/"));
        assertEquals("", Logic.pinterestOwner("https://www.pinterest.fr/pin/123/"));
        assertEquals("Recettes", Logic.autoCategory("Recette de gâteau facile"));
        assertEquals("", Logic.autoCategory("zzzz"));
        assertEquals(Logic.duplicateKey("https://x.test/a", "n", 1),
                     Logic.duplicateKey("https://x.test/a", "autre", 9));
    }
    @Test public void titleFromUrl() {
        assertTrue(Logic.titleFromUrl("https://www.pinterest.fr/pin/123456/").contains("Pinterest"));
        assertEquals("Mon beau salon", Logic.titleFromUrl("https://x.test/mon-beau-salon.jpg"));
    }
}
