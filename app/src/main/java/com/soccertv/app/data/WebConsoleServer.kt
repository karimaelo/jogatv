package com.soccertv.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder

class WebConsoleServer(
    private val port: Int = 8888,
    private val repo: PlaylistRepository,
    private val getAvailableLeagues: () -> List<String>,
    private val getAvailableTeams: () -> List<String>,
    private val onStateUpdated: () -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    fun start(scope: CoroutineScope) {
        if (serverJob?.isActive == true) return
        serverJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = ServerSocket(port)
                serverSocket = ss
                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    launch(Dispatchers.IO) {
                        handleClient(client)
                    }
                }
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    fun getLocalIpAddress(): String {
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "TV_IP"
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val addrs = intf.inetAddresses
                for (addr in addrs) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (!ip.startsWith("127.")) return ip
                    }
                }
            }
        }
        return "TV_IP"
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val out = sock.getOutputStream()

            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val rawTarget = parts[1]
            val path = rawTarget.substringBefore("?")
            val queryString = rawTarget.substringAfter("?", "")

            var contentLength = 0
            while (true) {
                val header = reader.readLine() ?: break
                if (header.isEmpty()) break
                if (header.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            if (method == "GET" && path == "/channels-search") {
                val params = parseForm(queryString)
                val q = params["q"].orEmpty().trim()
                val jsonBody = searchChannelsJson(q)
                writeHttpResponse(out, 200, "application/json; charset=utf-8", jsonBody)
                return
            }

            var statusBanner = ""
            if (method == "POST" && contentLength > 0) {
                val buf = CharArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val n = reader.read(buf, readTotal, contentLength - readTotal)
                    if (n <= 0) break
                    readTotal += n
                }
                val form = parseForm(String(buf, 0, readTotal))
                statusBanner = handlePost(path, form)
            }

            val html = renderHtml(statusBanner)
            writeHttpResponse(out, 200, "text/html; charset=utf-8", html)
        }
    }

    private suspend fun handlePost(path: String, form: Map<String, String>): String {
        return when (path) {
            "/add-xtream" -> {
                val name = form["name"].orEmpty()
                val url = form["serverUrl"].orEmpty()
                val user = form["username"].orEmpty()
                val pass = form["password"].orEmpty()
                if (url.isBlank() || user.isBlank() || pass.isBlank()) {
                    "Error: Server URL, username, and password are required."
                } else {
                    val res = repo.addXtreamSource(name, url, user, pass)
                    res.fold(
                        onSuccess = {
                            onStateUpdated()
                            "Added Xtream source '${it.name}' (${it.channelCount} channels)."
                        },
                        onFailure = { "Xtream error: ${it.message}" }
                    )
                }
            }
            "/add-m3u" -> {
                val name = form["name"].orEmpty()
                val url = form["m3uUrl"].orEmpty()
                if (url.isBlank()) {
                    "Error: M3U URL is required."
                } else {
                    val res = repo.addM3uSource(name, url)
                    res.fold(
                        onSuccess = {
                            onStateUpdated()
                            "Added M3U '${it.name}' (${it.channelCount} channels)."
                        },
                        onFailure = { "M3U error: ${it.message}" }
                    )
                }
            }
            "/refresh-source" -> {
                val id = form["id"].orEmpty()
                val res = repo.refreshSource(id)
                res.fold(
                    onSuccess = {
                        onStateUpdated()
                        "Refreshed playlist ($it channels)."
                    },
                    onFailure = { "Refresh failed: ${it.message}" }
                )
            }
            "/delete-source" -> {
                val id = form["id"].orEmpty()
                repo.removeSource(id)
                onStateUpdated()
                "Playlist removed."
            }
            "/toggle-team" -> {
                val team = form["team"].orEmpty().trim()
                if (team.isNotEmpty()) {
                    repo.toggleFavoriteTeam(team)
                    onStateUpdated()
                }
                "Updated favorite teams."
            }
            "/toggle-league" -> {
                val league = form["league"].orEmpty().trim()
                if (league.isNotEmpty()) {
                    repo.toggleFavoriteLeague(league)
                    onStateUpdated()
                }
                "Updated favorite leagues."
            }
            "/toggle-channel" -> {
                val channelId = form["channelId"].orEmpty().trim()
                if (channelId.isNotEmpty()) {
                    repo.toggleFavoriteChannel(channelId)
                    onStateUpdated()
                }
                "Updated favorite channels."
            }
            else -> ""
        }
    }

    private suspend fun searchChannelsJson(query: String): String {
        if (query.length < 2) return "[]"
        val channels = repo.getChannels()
        val favChannels = repo.getFavoriteChannels()
        val hits = channels.asSequence()
            .filter { it.name.contains(query, ignoreCase = true) || it.groupTitle.contains(query, ignoreCase = true) }
            .take(25)
            .toList()
        return buildString {
            append("[")
            hits.forEachIndexed { idx, ch ->
                if (idx > 0) append(",")
                val idEsc = jsonEsc(ch.id)
                val nameEsc = jsonEsc(ch.name)
                val grpEsc = jsonEsc(ch.groupTitle)
                val isFav = ch.id in favChannels
                append("{\"id\":\"$idEsc\",\"name\":\"$nameEsc\",\"group\":\"$grpEsc\",\"fav\":$isFav}")
            }
            append("]")
        }
    }

    private fun jsonEsc(s: String): String {
        return s.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", " ")
            .replace("\r", " ")
    }

    private suspend fun renderHtml(banner: String): String {
        val sources = repo.getSources()
        val favTeams = repo.getFavoriteTeams()
        val favLeagues = repo.getFavoriteLeagues()
        val favChannelIds = repo.getFavoriteChannels()
        val favChannelList = repo.getChannels().filter { it.id in favChannelIds }.sortedBy { it.name }
        val allLeagues = (getAvailableLeagues() + favLeagues).distinct().sorted()
        val allTeams = (getAvailableTeams() + favTeams).distinct().sorted()

        val sb = StringBuilder()
        sb.append(
            """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width,initial-scale=1" />
              <title>JogaTV Web Console</title>
              <style>
                body { font-family: -apple-system, system-ui, sans-serif; background:#0b1120; color:#f8fafc; margin:0; padding:20px; }
                .wrap { max-width: 900px; margin: 0 auto; }
                h1 { color:#22c55e; margin-bottom:4px; }
                .sub { color:#94a3b8; margin-bottom:20px; }
                .banner { background:#1e3a5f; border:1px solid #38bdf8; color:#e0f2fe; padding:12px 16px; border-radius:10px; margin-bottom:18px; }
                .grid { display:grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap:16px; }
                .card { background:#162032; border:1px solid #243044; border-radius:14px; padding:18px; margin-bottom:16px; }
                h2 { margin-top:0; font-size:18px; }
                label { display:block; color:#94a3b8; font-size:13px; margin-top:10px; }
                input[type=text], input[type=password], input[type=url] {
                  width:100%; box-sizing:border-box; padding:10px; margin-top:4px; border-radius:8px;
                  border:1px solid #334155; background:#0b1120; color:#fff; font-size:14px;
                }
                button {
                  margin-top:14px; padding:10px 16px; border-radius:8px; border:0; cursor:pointer;
                  background:#22c55e; color:#000; font-weight:700; font-size:14px;
                }
                button.sec { background:#334155; color:#fff; margin-top:0; padding:6px 12px; font-size:12px; }
                button.del { background:#7f1d1d; color:#fecaca; margin-top:0; padding:6px 12px; font-size:12px; }
                .row { display:flex; justify-content:space-between; align-items:center; padding:8px 0; border-bottom:1px solid #243044; }
                .chips { display:flex; flex-wrap:wrap; gap:8px; margin-top:10px; }
                .chip-btn {
                  margin-top:0; padding:7px 12px; border-radius:20px; border:1px solid #334155;
                  background:#0b1120; color:#e2e8f0; font-weight:500; font-size:13px;
                }
                .chip-btn.active { background:#22c55e; color:#000; border-color:#22c55e; font-weight:700; }
              </style>
            </head>
            <body>
            <div class="wrap">
              <h1 style="display:flex;align-items:center;gap:12px;">
                <svg width="36" height="36" viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg">
                  <defs><linearGradient id="jg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#34D399"/><stop offset="52%" stop-color="#22C55E"/><stop offset="100%" stop-color="#15803D"/></linearGradient></defs>
                  <rect width="108" height="108" rx="26" fill="url(#jg)"/>
                  <path d="M54,34 L73,47.8 L65.7,70 L42.3,70 L35,47.8 Z" fill="#0A381F" fill-opacity="0.44"/>
                  <circle cx="54" cy="54" r="35" fill="none" stroke="#fff" stroke-width="4.6"/>
                  <path d="M54,34 L73,47.8 L65.7,70 L42.3,70 L35,47.8 Z" fill="none" stroke="#fff" stroke-width="3.2" stroke-linejoin="round"/>
                  <path d="M54,34 L54,25 M43,20 L54,25 L65,20 M73,47.8 L81,45 M82,34 L81,45 L89,54 M65.7,70 L70,76 M81,74 L70,76 L64,86 M42.3,70 L38,76 M44,86 L38,76 L27,74 M35,47.8 L27,45 M19,54 L27,45 L26,34" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>
                  <path d="M48.5,46.8 L63.5,55.2 L48.5,63.6 Z" fill="#fff" stroke="#fff" stroke-width="3" stroke-linejoin="round"/>
                </svg>
                <span><span style="color:#fff;">Joga</span>TV Web Console</span>
              </h1>
              <div class="sub">Manage playlists, favorite teams, and favorite leagues on your TV.</div>
            """.trimIndent()
        )

        if (banner.isNotBlank()) {
            sb.append("<div class='banner'>${esc(banner)}</div>")
        }

        sb.append("<div class='grid'>")
        // Xtream form
        sb.append(
            """
            <div class="card">
              <h2>Add Xtream Codes Login</h2>
              <form method="POST" action="/add-xtream">
                <label>Name (optional)</label><input type="text" name="name" placeholder="My IPTV" />
                <label>Server URL</label><input type="text" name="serverUrl" placeholder="http://host:8080" required />
                <label>Username</label><input type="text" name="username" required />
                <label>Password</label><input type="password" name="password" required />
                <button type="submit">Connect &amp; Load Channels</button>
              </form>
            </div>
            """.trimIndent()
        )
        // M3U form
        sb.append(
            """
            <div class="card">
              <h2>Add M3U Playlist Link</h2>
              <form method="POST" action="/add-m3u">
                <label>Name (optional)</label><input type="text" name="name" placeholder="Sports M3U" />
                <label>M3U / M3U8 URL</label><input type="url" name="m3uUrl" placeholder="http://..." required />
                <button type="submit">Load M3U Playlist</button>
              </form>
            </div>
            """.trimIndent()
        )
        sb.append("</div>")

        // Saved playlists
        sb.append("<div class='card'><h2>Saved Playlists (${sources.size})</h2>")
        if (sources.isEmpty()) {
            sb.append("<p style='color:#94a3b8'>No playlists added yet.</p>")
        } else {
            for (src in sources) {
                sb.append(
                    """
                    <div class="row">
                      <div><b>${esc(src.name)}</b> <span style="color:#22c55e">(${src.type.name} • ${src.channelCount} ch)</span></div>
                      <div style="display:flex;gap:8px">
                        <form method="POST" action="/refresh-source"><input type="hidden" name="id" value="${esc(src.id)}" /><button class="sec" type="submit">Refresh</button></form>
                        <form method="POST" action="/delete-source"><input type="hidden" name="id" value="${esc(src.id)}" /><button class="del" type="submit">Delete</button></form>
                      </div>
                    </div>
                    """.trimIndent()
                )
            }
        }
        sb.append("</div>")

        // Favorite Leagues
        sb.append("<div class='card'><h2>Favorite Leagues (${favLeagues.size})</h2>")
        sb.append("<div class='chips'>")
        for (lg in allLeagues) {
            val active = lg in favLeagues
            val cls = if (active) "chip-btn active" else "chip-btn"
            val star = if (active) "★ " else "☆ "
            sb.append(
                "<form method='POST' action='/toggle-league'><input type='hidden' name='league' value='${esc(lg)}' /><button class='$cls' type='submit'>$star${esc(lg)}</button></form>"
            )
        }
        sb.append("</div></div>")

        // Favorite Teams with live auto-suggest
        sb.append(
            """
            <div class="card">
              <h2>Favorite Teams (${favTeams.size})</h2>
              <form id="team-form" method="POST" action="/toggle-team" style="display:flex;gap:8px;align-items:center">
                <input id="team-input" type="text" name="team" placeholder="Start typing a team (e.g. Inter...)" autocomplete="off" required style="margin-top:0" />
                <button type="submit" style="margin-top:0;white-space:nowrap">Add / Toggle</button>
              </form>
              <div id="team-suggest" class="chips" style="margin-top:8px"></div>
              <div class="chips" style="margin-top:12px">
            """.trimIndent()
        )
        for (tm in favTeams.sorted()) {
            sb.append(
                "<form method='POST' action='/toggle-team'><input type='hidden' name='team' value='${esc(tm)}' /><button class='chip-btn active' type='submit'>★ ${esc(tm)}</button></form>"
            )
        }
        sb.append("</div></div>")

        // Favorite Channels with live search
        sb.append(
            """
            <div class="card">
              <h2>Favorite Channels (${favChannelList.size})</h2>
              <form id="ch-form" method="POST" action="/toggle-channel" style="display:flex;gap:8px;align-items:center">
                <input id="ch-id-input" type="hidden" name="channelId" value="" />
                <input id="ch-search" type="text" placeholder="Search your channels to favorite (e.g. beIN, Sky, TNT...)" autocomplete="off" style="margin-top:0" />
              </form>
              <div id="ch-suggest" class="chips" style="margin-top:8px"></div>
              <div class="chips" style="margin-top:12px">
            """.trimIndent()
        )
        for (ch in favChannelList) {
            sb.append(
                "<form method='POST' action='/toggle-channel'><input type='hidden' name='channelId' value='${esc(ch.id)}' /><button class='chip-btn active' type='submit'>★ ${esc(ch.name)} ✕</button></form>"
            )
        }
        sb.append("</div></div>")

        val jsTeams = allTeams.joinToString(",") { "\"" + it.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" }
        val jsFavs = favTeams.joinToString(",") { "\"" + it.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" }
        sb.append(
            """
            <script>
              (function() {
                const teams = [$jsTeams];
                const favs = new Set([$jsFavs]);
                const input = document.getElementById('team-input');
                const box = document.getElementById('team-suggest');
                const form = document.getElementById('team-form');
                function render(q) {
                  box.innerHTML = '';
                  const term = (q || '').trim().toLowerCase();
                  if (!term) return;
                  const hits = teams.filter(t => t.toLowerCase().includes(term)).slice(0, 12);
                  for (const name of hits) {
                    const btn = document.createElement('button');
                    btn.type = 'button';
                    btn.className = favs.has(name) ? 'chip-btn active' : 'chip-btn';
                    btn.textContent = (favs.has(name) ? '★ ' : '+ ') + name;
                    btn.onclick = function() {
                      input.value = name;
                      form.submit();
                    };
                    box.appendChild(btn);
                  }
                }
                input.addEventListener('input', function() { render(input.value); });

                const chInput = document.getElementById('ch-search');
                const chBox = document.getElementById('ch-suggest');
                const chForm = document.getElementById('ch-form');
                const chIdInput = document.getElementById('ch-id-input');
                let chTimer = null;
                chInput.addEventListener('input', function() {
                  clearTimeout(chTimer);
                  const q = (chInput.value || '').trim();
                  if (q.length < 2) { chBox.innerHTML = ''; return; }
                  chTimer = setTimeout(async function() {
                    try {
                      const res = await fetch('/channels-search?q=' + encodeURIComponent(q));
                      const items = await res.json();
                      chBox.innerHTML = '';
                      for (const ch of items) {
                        const btn = document.createElement('button');
                        btn.type = 'button';
                        btn.className = ch.fav ? 'chip-btn active' : 'chip-btn';
                        btn.textContent = (ch.fav ? '★ ' : '+ ') + ch.name;
                        btn.onclick = function() {
                          chIdInput.value = ch.id;
                          chForm.submit();
                        };
                        chBox.appendChild(btn);
                      }
                    } catch (e) {}
                  }, 180);
                });
              })();
            </script>
            """.trimIndent()
        )

        sb.append("</div></body></html>")
        return sb.toString()
    }

    private fun parseForm(body: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (pair in body.split("&")) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[k] = v
            }
        }
        return map
    }

    private fun writeHttpResponse(out: OutputStream, status: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $status OK\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun esc(s: String): String {
        return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }
}
