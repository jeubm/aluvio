package com.nuvio.tv.core.server

import com.nuvio.tv.core.backup.PhoneBackup
import fi.iki.elonen.NanoHTTPD
import java.util.UUID

/** A one-page upload for the phone's backup. The path carries a token only the QR shows. */
class PhoneBackupServer private constructor(
    private val page: String,
    private val onFile: (String) -> Boolean,
    private val downloads: Map<String, () -> String>,
    port: Int,
) : NanoHTTPD(port) {
    val path = "/" + UUID.randomUUID().toString().replace("-", "")

    override fun serve(session: IHTTPSession): Response = when {
        session.method == Method.GET && session.uri.startsWith("$path/") -> download(session.uri.removePrefix("$path/"))
        session.uri != path -> newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
        session.method == Method.GET -> newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", page)
        session.method == Method.POST -> upload(session)
        else -> newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
    }

    private fun download(name: String): Response {
        val content = downloads[name]?.let { runCatching(it).getOrNull() }
            ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
        return newFixedLengthResponse(Response.Status.OK, "application/octet-stream", content)
            .apply { addHeader("Content-Disposition", "attachment; filename=\"$name\"") }
    }

    private fun upload(session: IHTTPSession): Response {
        val length = session.headers["content-length"]?.toLongOrNull()
        if (length == null || length <= 0 || length > PhoneBackup.MAX_BYTES) return answer(false)
        val bytes = ByteArray(length.toInt())
        var offset = 0
        while (offset < bytes.size) {
            val read = session.inputStream.read(bytes, offset, bytes.size - offset)
            if (read <= 0) break
            offset += read
        }
        return answer(offset == bytes.size && onFile(bytes.decodeToString()))
    }

    private fun answer(ok: Boolean): Response = newFixedLengthResponse(
        if (ok) Response.Status.OK else Response.Status.BAD_REQUEST, MIME_PLAINTEXT, if (ok) "ok" else "invalid",
    )

    companion object {
        /**
         * [pick], [sent] and [failed] are the page's texts, already in the TV's language. [links] are the files
         * this TV offers: file name, link text and content.
         */
        fun start(
            pick: String, sent: String, failed: String,
            links: List<Triple<String, String, () -> String>>,
            onFile: (String) -> Boolean,
        ): PhoneBackupServer? {
            fun html(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")
            val page = """<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<body style="background:#111;color:#eee;font:18px sans-serif;text-align:center;padding:40px 20px">
<p>${html(pick)}</p><input type="file" id="f" accept=".json,application/json">
<p id="r" data-ok="${html(sent)}" data-no="${html(failed)}"></p>
<script>f.onchange=()=>fetch(location.pathname,{method:"POST",body:f.files[0]})
.then(a=>{r.textContent=a.ok?r.dataset.ok:r.dataset.no}).catch(()=>{r.textContent=r.dataset.no})</script>"""
            for (port in 8105 until 8115) {
                val downloads = links.associate { (name, _, content) -> name to content }
                // The path is only known once the server exists, so the links hang from the page's own.
                val anchors = links.joinToString("") { (name, text, _) ->
                    "<p><a style=\"color:#9cf\" data-file=\"$name\" href=\"#\">${html(text)}</a></p>"
                }
                val script = "<script>document.querySelectorAll('a[data-file]').forEach(a=>a.href=location.pathname+'/'+a.dataset.file)</script>"
                val server = PhoneBackupServer(page + anchors + script, onFile, downloads, port)
                if (runCatching { server.start(SOCKET_READ_TIMEOUT, false) }.isSuccess) return server
            }
            return null
        }
    }
}
