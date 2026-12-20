package com.leaf.pinterestrecovery;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/**
 * Fournisseur de fichiers maison (remplace androidx FileProvider, même autorité
 * com.leaf.pinterestrecovery.files que l'ancienne version) : sert uniquement les fichiers de la
 * bibliothèque interne, en lecture, aux applications choisies par l'utilisateur.
 */
public class ShareProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    private File fileFor(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null) return null;
        name = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        File f = new File(new File(getContext().getFilesDir(), "library"), name);
        try {
            String canon = f.getCanonicalPath();
            String base = new File(getContext().getFilesDir(), "library").getCanonicalPath();
            if (!canon.startsWith(base)) return null;
        } catch (Exception e) { return null; }
        return f;
    }
    public static Uri uriFor(String authority, File f) {
        return Uri.parse("content://" + authority + "/" + Uri.encode(f.getName()));
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = fileFor(uri);
        if (f == null || !f.exists()) throw new FileNotFoundException(String.valueOf(uri));
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri, String[] projection, String sel, String[] args, String sort) {
        MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        File f = fileFor(uri);
        if (f != null && f.exists()) c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }
    @Override public String getType(Uri uri) {
        File f = fileFor(uri);
        if (f == null) return "application/octet-stream";
        String ext = Logic.ext(f.getName());
        String mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mime != null ? mime : "application/octet-stream";
    }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
