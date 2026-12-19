package com.vidensa.app;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Recursively lists a picked folder (SAF tree) into queue items, keeping the relative sub-folder of each file. */
public final class BatchScanner {
    private BatchScanner() {}

    public static String treeName(Context c, Uri tree) {
        Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        try (Cursor cur = c.getContentResolver().query(doc, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst() && cur.getString(0) != null) return cur.getString(0);
        } catch (Exception ignored) {}
        String id = DocumentsContract.getTreeDocumentId(tree);
        int k = Math.max(id.lastIndexOf('/'), id.lastIndexOf(':'));
        return k >= 0 && k < id.length() - 1 ? id.substring(k + 1) : "Folder";
    }

    /** @param onCount called (on the scanning thread) with the number of files found so far. */
    public static List<Batch.Item> scan(Context c, Uri tree, IntConsumer onCount) {
        List<Batch.Item> out = new ArrayList<>();
        walk(c.getContentResolver(), tree, DocumentsContract.getTreeDocumentId(tree), "", out, onCount, 0);
        // videos first in each folder order is kept; overall: by folder then name
        out.sort((a, b) -> { int x = a.relDir.compareToIgnoreCase(b.relDir); return x != 0 ? x : a.name.compareToIgnoreCase(b.name); });
        return out;
    }

    private static void walk(ContentResolver cr, Uri tree, String docId, String rel, List<Batch.Item> out, IntConsumer onCount, int depth) {
        if (depth > 24) return;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
        String[] cols = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE};
        List<String[]> dirs = new ArrayList<>();
        try (Cursor cur = cr.query(children, cols, null, null, null)) {
            if (cur == null) return;
            while (cur.moveToNext()) {
                String id = cur.getString(0), name = cur.getString(1), mime = cur.getString(2);
                boolean dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                if (BatchPlanner.skipEntry(name, dir)) continue;
                if (dir) { dirs.add(new String[]{id, name}); continue; }
                Batch.Item it = new Batch.Item();
                it.srcUri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString();
                it.name = name; it.mime = mime == null ? "application/octet-stream" : mime; it.relDir = rel;
                it.sizeBytes = cur.isNull(3) ? 0 : cur.getLong(3);
                it.isVideo = BatchPlanner.isVideo(name, mime);
                it.ext = BatchPlanner.outExt(name);
                out.add(it);
                if (onCount != null && out.size() % 20 == 0) onCount.accept(out.size());   // throttled UI updates
            }
        } catch (Exception ignored) {}
        for (String[] d : dirs) walk(cr, tree, d[0], rel.isEmpty() ? d[1] : rel + "/" + d[1], out, onCount, depth + 1);
    }
}
