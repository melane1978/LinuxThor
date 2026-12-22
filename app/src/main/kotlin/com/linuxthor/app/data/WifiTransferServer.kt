package com.linuxthor.app.data

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight embedded HTTP server for wireless ROM and BIOS uploads over the local Wi-Fi LAN.
 * Streams uploaded files directly to disk in 64 KB chunks so multi-GB Switch/PS2 ROMs never
 * exhaust RAM, protects uploads with a per-session 4-digit PIN, and strictly prevents path traversal.
 */
class WifiTransferServer(
    private val romRootDir: File,
    private val availableFoldersProvider: () -> List<String>,
    private val onFileUploaded: (folder: String, file: File) -> Unit
) {
    private val running = AtomicBoolean(false)
    private val uploadedCount = AtomicInteger(0)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val clientPool = Executors.newFixedThreadPool(4)

    @Volatile
    var port: Int = 0
        private set

    @Volatile
    var pin: String = ""
        private set

    val isRunning: Boolean
        get() = running.get()

    val totalUploadedFiles: Int
        get() = uploadedCount.get()

    /** Starts the server on port 8080 (or the next free port) and returns the LAN URL and PIN. */
    fun start(): Result<Pair<String, String>> {
        if (running.get()) {
            val ip = detectLocalLanIp() ?: "127.0.0.1"
            return Result.success("http://$ip:$port" to pin)
        }
        return runCatching {
            val socket = bindAvailablePort()
            serverSocket = socket
            port = socket.localPort
            pin = generatePin()
            uploadedCount.set(0)
            running.set(true)

            acceptThread = Thread({
                while (running.get()) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    clientPool.execute { handleClient(client) }
                }
            }, "LinuxThor-WifiTransfer").apply {
                isDaemon = true
                start()
            }

            val ip = detectLocalLanIp() ?: "127.0.0.1"
            "http://$ip:$port" to pin
        }
    }

    /** Stops accepting connections and releases the listening socket cleanly. */
    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
    }

    private fun bindAvailablePort(): ServerSocket {
        for (candidate in 8080..8089) {
            val bound = runCatching { ServerSocket(candidate) }.getOrNull()
            if (bound != null) return bound
        }
        return ServerSocket(0)
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream(), BUFFER_SIZE)
            val output = sock.getOutputStream()

            val requestLine = readLineCrlf(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                sendResponse(output, 400, "text/plain", "Bad Request")
                return
            }
            val method = parts[0].uppercase()
            val rawTarget = parts[1]
            val path = rawTarget.substringBefore('?')
            val query = parseQueryParams(rawTarget.substringAfter('?', ""))

            val headers = HashMap<String, String>()
            while (true) {
                val line = readLineCrlf(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            when {
                method == "GET" && path == "/" -> {
                    sendResponse(output, 200, "text/html; charset=utf-8", buildWebPageHtml())
                }
                method == "GET" && path == "/api/folders" -> {
                    if (!isPinValid(query["pin"] ?: headers["x-thor-pin"])) {
                        sendResponse(output, 403, "application/json", """{"error":"Invalid PIN"}""")
                        return
                    }
                    val folders = buildFolderList()
                    val freeBytes = runCatching { romRootDir.usableSpace }.getOrDefault(0L)
                    val jsonFolders = folders.joinToString(",") { "\"${escapeJson(it)}\"" }
                    sendResponse(
                        output,
                        200,
                        "application/json",
                        """{"folders":[$jsonFolders],"freeBytes":$freeBytes,"uploadedCount":${uploadedCount.get()}}"""
                    )
                }
                method == "POST" && path == "/api/upload" -> {
                    handleUpload(input, output, query, headers)
                }
                else -> {
                    sendResponse(output, 404, "text/plain", "Not Found")
                }
            }
        }
    }

    private fun handleUpload(
        input: InputStream,
        output: OutputStream,
        query: Map<String, String>,
        headers: Map<String, String>
    ) {
        if (!isPinValid(query["pin"] ?: headers["x-thor-pin"])) {
            sendResponse(output, 403, "application/json", """{"error":"Invalid PIN"}""")
            return
        }

        val folder = sanitizeFolderName(query["folder"].orEmpty())
        val fileName = sanitizeFileName(query["filename"].orEmpty())
        if (folder == null || fileName == null) {
            sendResponse(output, 400, "application/json", """{"error":"Invalid folder or filename"}""")
            return
        }

        val contentLength = headers["content-length"]?.toLongOrNull()
        if (contentLength == null || contentLength <= 0L) {
            sendResponse(output, 411, "application/json", """{"error":"Missing or empty Content-Length"}""")
            return
        }

        val targetDir = resolveSafeTargetDir(romRootDir, folder)
        if (targetDir == null) {
            sendResponse(output, 400, "application/json", """{"error":"Unsafe target directory"}""")
            return
        }
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            sendResponse(output, 500, "application/json", """{"error":"Could not create target folder"}""")
            return
        }

        val finalFile = File(targetDir, fileName)
        val tempFile = File(targetDir, ".$fileName.thorpart")
        var copied = 0L
        try {
            FileOutputStream(tempFile).use { fos ->
                val buf = ByteArray(BUFFER_SIZE)
                var remaining = contentLength
                while (remaining > 0L) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val n = input.read(buf, 0, toRead)
                    if (n < 0) break
                    fos.write(buf, 0, n)
                    copied += n
                    remaining -= n
                }
                fos.flush()
            }

            if (copied != contentLength) {
                tempFile.delete()
                sendResponse(output, 400, "application/json", """{"error":"Incomplete upload"}""")
                return
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val total = uploadedCount.incrementAndGet()
            onFileUploaded(folder, finalFile)
            sendResponse(
                output,
                200,
                "application/json",
                """{"ok":true,"folder":"${escapeJson(folder)}","fileName":"${escapeJson(fileName)}","bytes":$copied,"uploadedCount":$total}"""
            )
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            sendResponse(
                output,
                500,
                "application/json",
                """{"error":"${escapeJson(e.message ?: "Write error")}"}"""
            )
        }
    }

    private fun buildFolderList(): List<String> {
        val base = LinkedHashSet<String>()
        availableFoldersProvider().forEach { f ->
            sanitizeFolderName(f)?.let { base += it }
        }
        // Always include bios so users can wirelessly drop BIOS/keys too
        base += "bios"
        return base.sortedBy { it.lowercase() }
    }

    private fun isPinValid(candidate: String?): Boolean {
        return !candidate.isNullOrBlank() && candidate.trim() == pin
    }

    private fun readLineCrlf(input: InputStream): String? {
        val out = ByteArrayOutputStream(128)
        var prev = -1
        var readAny = false
        while (out.size() < MAX_HEADER_LINE_BYTES) {
            val b = input.read()
            if (b == -1) break
            readAny = true
            if (b == '\n'.code) {
                break
            }
            if (prev == '\r'.code) {
                out.write(prev)
            }
            if (b != '\r'.code) {
                out.write(b)
            }
            prev = b
        }
        return if (!readAny && out.size() == 0) null else out.toString(StandardCharsets.UTF_8.name())
    }

    private fun sendResponse(output: OutputStream, code: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val reason = when (code) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            411 -> "Length Required"
            else -> "Internal Server Error"
        }
        val header = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun buildWebPageHtml(): String = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <title>LinuxThor Wi-Fi Transfer</title>
        <style>
          body{margin:0;background:#090d12;color:#e5f0eb;font-family:system-ui,-apple-system,sans-serif;padding:20px;}
          .wrap{max-width:640px;margin:0 auto;}
          .card{background:#111821;border:1px solid #22c55e55;border-radius:14px;padding:18px;margin-bottom:16px;}
          h1{margin:0 0 6px;font-size:20px;color:#4ade80;font-family:monospace;}
          .sub{margin:0 0 14px;font-size:13px;color:#94a3b8;}
          label{display:block;font-size:12px;color:#94a3b8;margin-bottom:6px;}
          input,select{width:100%;box-sizing:border-box;background:#090d12;color:#e5f0eb;border:1px solid #334155;border-radius:8px;padding:10px;font-size:14px;margin-bottom:12px;}
          button{background:#22c55e;color:#052e16;border:none;border-radius:8px;padding:10px 16px;font-weight:700;font-size:14px;cursor:pointer;}
          .drop{border:2px dashed #22c55e88;border-radius:12px;padding:28px 16px;text-align:center;cursor:pointer;transition:.15s;}
          .drop.over{background:#22c55e18;border-color:#4ade80;}
          .bar-bg{height:10px;background:#1e293b;border-radius:99px;overflow:hidden;margin:10px 0;}
          .bar{height:100%;width:0;background:#4ade80;transition:width .1s;}
          .log{font-family:monospace;font-size:12px;color:#cbd5e1;white-space:pre-line;max-height:220px;overflow:auto;}
          .err{color:#f87171;} .ok{color:#4ade80;} .hide{display:none;}
        </style>
        </head>
        <body>
        <div class="wrap">
          <div class="card">
            <h1>tux@ayn-thor:~$ ./wifi_transfer</h1>
            <p class="sub">Drop ROMs or BIOS files directly onto your AYN Thor over local Wi-Fi.</p>
            <div id="pinBox">
              <label for="pinInput">4-digit PIN shown on your Thor</label>
              <input id="pinInput" type="password" inputmode="numeric" maxlength="8" placeholder="Enter PIN">
              <button onclick="unlock()">Connect</button>
              <p id="pinErr" class="err"></p>
            </div>
            <div id="uploadBox" class="hide">
              <p id="freeInfo" class="sub"></p>
              <label for="folderSelect">Destination folder under ROMs/</label>
              <select id="folderSelect"></select>
              <div id="dropZone" class="drop" onclick="document.getElementById('fileInput').click()">
                <strong>Drop ROM / BIOS files here</strong><br>
                <span class="sub">or click to browse (supports multi-GB files)</span>
              </div>
              <input id="fileInput" type="file" multiple class="hide">
              <div class="bar-bg"><div id="bar" class="bar"></div></div>
              <div id="status" class="sub">Ready</div>
            </div>
          </div>
          <div class="card">
            <div class="log" id="log">Waiting for connection...</div>
          </div>
        </div>
        <script>
        let activePin = sessionStorage.getItem('thor_pin') || '';
        const logEl = document.getElementById('log');
        function addLog(msg, cls){ logEl.textContent = msg + '\n' + logEl.textContent; }
        function fmtSize(b){ if(b>=1e9) return (b/1073741824).toFixed(2)+' GB'; if(b>=1e6) return (b/1048576).toFixed(1)+' MB'; return Math.round(b/1024)+' KB'; }
        async function unlock(autoPin){
          const p = (autoPin || document.getElementById('pinInput').value || '').trim();
          const err = document.getElementById('pinErr');
          err.textContent = '';
          const res = await fetch('/api/folders?pin=' + encodeURIComponent(p));
          if(!res.ok){ err.textContent = 'Wrong PIN. Check the PIN shown in LinuxThor Settings.'; return; }
          const data = await res.json();
          activePin = p;
          sessionStorage.setItem('thor_pin', p);
          const sel = document.getElementById('folderSelect');
          sel.innerHTML = data.folders.map(f => '<option value="'+f+'">'+f+'/</option>').join('');
          document.getElementById('freeInfo').textContent = 'Free space on Thor: ' + fmtSize(data.freeBytes);
          document.getElementById('pinBox').classList.add('hide');
          document.getElementById('uploadBox').classList.remove('hide');
          addLog('Connected! Select a console folder and drop files.');
        }
        async function uploadFiles(files){
          const folder = document.getElementById('folderSelect').value;
          const bar = document.getElementById('bar');
          const status = document.getElementById('status');
          for(const file of files){
            await new Promise((resolve) => {
              const xhr = new XMLHttpRequest();
              const url = '/api/upload?folder=' + encodeURIComponent(folder) + '&filename=' + encodeURIComponent(file.name) + '&pin=' + encodeURIComponent(activePin);
              xhr.open('POST', url, true);
              xhr.upload.onprogress = (e) => {
                if(e.lengthComputable){
                  const pct = Math.round((e.loaded / e.total) * 100);
                  bar.style.width = pct + '%';
                  status.textContent = 'Uploading ' + file.name + ' (' + pct + '% • ' + fmtSize(e.loaded) + ' / ' + fmtSize(e.total) + ')';
                }
              };
              xhr.onload = () => {
                if(xhr.status === 200){
                  addLog('[OK] ' + folder + '/' + file.name + ' (' + fmtSize(file.size) + ')');
                  status.textContent = 'Uploaded ' + file.name + ' — auto-scanned on Thor!';
                } else {
                  addLog('[ERR] ' + file.name + ': ' + xhr.responseText);
                  status.textContent = 'Failed: ' + file.name;
                }
                resolve();
              };
              xhr.onerror = () => { addLog('[ERR] Network error uploading ' + file.name); resolve(); };
              xhr.send(file);
            });
          }
          bar.style.width = '0%';
        }
        const dz = document.getElementById('dropZone');
        dz.addEventListener('dragover', e => { e.preventDefault(); dz.classList.add('over'); });
        dz.addEventListener('dragleave', () => dz.classList.remove('over'));
        dz.addEventListener('drop', e => { e.preventDefault(); dz.classList.remove('over'); if(e.dataTransfer.files.length) uploadFiles(e.dataTransfer.files); });
        document.getElementById('fileInput').addEventListener('change', e => { if(e.target.files.length) uploadFiles(e.target.files); e.target.value=''; });
        if(activePin) unlock(activePin);
        </script>
        </body>
        </html>
    """.trimIndent()

    companion object {
        private const val BUFFER_SIZE = 64 * 1024
        private const val MAX_HEADER_LINE_BYTES = 8 * 1024
        private val SAFE_FOLDER_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9 _\\-]{0,47}$")
        private val random = SecureRandom()

        fun generatePin(): String = (1000 + random.nextInt(9000)).toString()

        /** Validates a target subfolder name under ROMs/ to block path traversal. */
        fun sanitizeFolderName(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.contains("..") || trimmed.contains('/') || trimmed.contains('\\')) {
                return null
            }
            return if (SAFE_FOLDER_REGEX.matches(trimmed)) trimmed else null
        }

        /** Strips any directory prefix and rejects hidden or traversal filenames. */
        fun sanitizeFileName(raw: String): String? {
            val normalized = raw.replace('\\', '/').substringAfterLast('/').trim()
            if (normalized.isEmpty() || normalized.startsWith(".") || normalized.contains("..")) {
                return null
            }
            if (normalized.any { it.code < 32 }) return null
            return normalized
        }

        /** Resolves [folder] under [romRootDir] and guarantees its canonical path stays inside [romRootDir]. */
        fun resolveSafeTargetDir(romRootDir: File, folder: String): File? {
            val safe = sanitizeFolderName(folder) ?: return null
            // Preserve exact existing on-disk folder casing if already present (e.g. "PSP" vs "psp")
            val existing = RomScanner.findDirectoryExactCase(romRootDir, safe)
            val candidate = existing ?: File(romRootDir, safe)
            val rootCanonical = runCatching { romRootDir.canonicalFile }.getOrNull() ?: return null
            val targetCanonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return null
            return if (targetCanonical.path.startsWith(rootCanonical.path + File.separator)) {
                candidate
            } else {
                null
            }
        }

        fun parseQueryParams(query: String): Map<String, String> {
            if (query.isBlank()) return emptyMap()
            val map = LinkedHashMap<String, String>()
            query.split("&").forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val key = urlDecode(pair.substring(0, eq))
                    val value = urlDecode(pair.substring(eq + 1))
                    map[key] = value
                }
            }
            return map
        }

        private fun urlDecode(value: String): String =
            runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)

        private fun escapeJson(text: String): String =
            text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", "")

        /** Finds the device's primary local Wi-Fi IPv4 address without requiring extra Android permissions. */
        fun detectLocalLanIp(): String? {
            val ifaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return null
            val candidates = mutableListOf<Pair<String, String>>()
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        candidates += iface.name.lowercase() to (addr.hostAddress ?: continue)
                    }
                }
            }
            return candidates.firstOrNull { it.first.startsWith("wlan") || it.first.startsWith("wifi") }?.second
                ?: candidates.firstOrNull()?.second
        }
    }
}
