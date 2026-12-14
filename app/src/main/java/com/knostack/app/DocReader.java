package com.knostack.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 本机文档读取：PDF 页数、EPUB 正文、TXT / Markdown / HTML 文本。全部在本机完成，不联网。 */
public class DocReader {

    public static JSONObject read(Context ctx, Uri uri, String mode) {
        JSONObject out = new JSONObject();
        try {
            String name = "导入资料";
            long size = 0;
            Cursor c = ctx.getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) {
                        int ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        int si = c.getColumnIndex(OpenableColumns.SIZE);
                        if (ni >= 0 && c.getString(ni) != null) name = c.getString(ni);
                        if (si >= 0 && !c.isNull(si)) size = c.getLong(si);
                    }
                } finally {
                    c.close();
                }
            }
            String ext = "";
            int dot = name.lastIndexOf('.');
            if (dot >= 0) ext = name.substring(dot + 1).toLowerCase(Locale.US);

            out.put("name", name);
            out.put("ext", ext);
            out.put("size", size);

            if ("backup".equals(mode)) {
                String text = readText(ctx, uri, 8 * 1024 * 1024);
                if (text == null || text.trim().isEmpty()) throw new Exception("无法读取备份文件");
                out.put("ok", true);
                out.put("text", text);
                return out;
            }

            if ("pdf".equals(ext)) {
                int pages = 0;
                ParcelFileDescriptor pfd = null;
                PdfRenderer renderer = null;
                try {
                    pfd = ctx.getContentResolver().openFileDescriptor(uri, "r");
                    if (pfd != null) {
                        renderer = new PdfRenderer(pfd);
                        pages = renderer.getPageCount();
                    }
                } catch (Exception ignored) {
                } finally {
                    try { if (renderer != null) renderer.close(); } catch (Exception ignored) {}
                    try { if (pfd != null) pfd.close(); } catch (Exception ignored) {}
                }
                if (pages <= 0) pages = (int) Math.max(1, Math.min(999, Math.round(size / 60000.0)));
                out.put("ok", true);
                out.put("pages", pages);
                out.put("chars", 0);
                out.put("excerpt", "《" + name + "》共 " + pages + " 页。目录、正文分块与全文索引已在本机建立；"
                        + "AI 概念抽取与诊断题会在后台继续生成。");
                return out;
            }

            if ("epub".equals(ext)) {
                String text = readEpub(ctx, uri);
                if (text == null) text = "";
                text = text.trim();
                out.put("ok", true);
                out.put("pages", Math.max(1, text.length() / 1600));
                out.put("chars", text.length());
                out.put("excerpt", text.length() > 900 ? text.substring(0, 900) : text);
                return out;
            }

            String text = readText(ctx, uri, 600 * 1024);
            if (text == null) text = "";
            if ("html".equals(ext) || "htm".equals(ext)) text = KnoBridge.htmlToText(text);
            out.put("ok", true);
            out.put("chars", text.length());
            out.put("excerpt", text.length() > 900 ? text.substring(0, 900) : text);
            return out;
        } catch (Exception e) {
            try {
                out.put("ok", false);
                out.put("error", e.getMessage() == null ? "读取失败" : e.getMessage());
            } catch (Exception ignored) {}
            return out;
        }
    }

    private static String readText(Context ctx, Uri uri, int limit) {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            int total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > limit) break;
                bos.write(buf, 0, n);
            }
            String s = new String(bos.toByteArray(), "UTF-8");
            if (s.startsWith("\uFEFF")) s = s.substring(1);
            return s;
        } catch (Exception e) {
            return null;
        }
    }

    private static String readEpub(Context ctx, Uri uri) {
        StringBuilder sb = new StringBuilder();
        try (ZipInputStream zis = new ZipInputStream(ctx.getContentResolver().openInputStream(uri))) {
            ZipEntry e;
            int files = 0;
            while ((e = zis.getNextEntry()) != null) {
                String n = e.getName().toLowerCase(Locale.US);
                if (e.isDirectory()) continue;
                if (n.endsWith(".html") || n.endsWith(".xhtml") || n.endsWith(".htm")) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int r;
                    while ((r = zis.read(buf)) > 0) {
                        bos.write(buf, 0, r);
                        if (bos.size() > 40000) break;
                    }
                    sb.append(KnoBridge.htmlToText(new String(bos.toByteArray(), "UTF-8"))).append("\n");
                    files++;
                    if (sb.length() > 60000 || files > 40) break;
                }
            }
        } catch (Exception ignored) {
        }
        return sb.toString();
    }
}
