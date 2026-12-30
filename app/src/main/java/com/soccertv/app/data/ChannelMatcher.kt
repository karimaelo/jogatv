package com.soccertv.app.data

object ChannelMatcher {

    data class IndexedChannel(
        val channel: Channel,
        val normName: String,
        val isSportsGroup: Boolean
    )

    private val stopWords = setOf(
        "hd", "fhd", "uhd", "4k", "sd", "raw", "hevc", "h265", "60fps", "50fps",
        "uk", "us", "usa", "ca", "au", "en", "es", "fr", "de", "ar", "pt", "it",
        "vip", "tv", "channel", "ch", "stream", "backup", "alt", "plus", "network",
        "live", "sport", "sports", "the", "fc", "cf", "sc", "afc", "united", "city"
    )

    private val sportsGroupKeywords = arrayOf(
        "sport", "soccer", "football", "futbol", "epl", "premier", "ucl", "champions",
        "bein", "sky sports", "tnt", "dazn", "espn", "nbc", "peacock", "ppv", "event",
        "laliga", "serie a", "bundesliga", "mls", "tsn", "sportsnet", "supersport",
        "sport tv", "sporttv", "alkass", "ssc", "canal+"
    )

    private val leagueBroadcasters: Map<String, List<String>> = mapOf(
        "eng.1" to listOf("sky sports premier", "sky sports main", "tnt sports", "usa network", "nbc", "peacock", "bein sports", "hub premier", "supersport premier", "tsn", "fubo", "optus", "canal+ premier"),
        "eng.2" to listOf("sky sports football", "sky sports+", "espn", "paramount", "bein sports", "dazn"),
        "uefa.champions" to listOf("tnt sports", "cbs", "paramount", "bein sports", "dazn", "movistar", "canal+", "supersport", "sony ten"),
        "uefa.europa" to listOf("tnt sports", "cbs", "paramount", "bein sports", "dazn", "movistar", "canal+"),
        "esp.1" to listOf("espn", "espn+", "espn deportes", "laliga", "movistar", "dazn", "premier sports", "bein sports", "tsn"),
        "ita.1" to listOf("paramount", "cbs", "tnt sports", "dazn", "bein sports", "fubo", "arena sport"),
        "ger.1" to listOf("espn", "espn+", "sky sport bundesliga", "dazn", "bein sports", "sportsnet"),
        "fra.1" to listOf("bein sports", "dazn", "fubo", "canal+"),
        "usa.1" to listOf("mls", "apple tv", "fox", "fs1", "tsn"),
        "eng.fa" to listOf("espn", "espn+", "bbc", "itv", "sportsnet", "bein sports"),
        "eng.league_cup" to listOf("sky sports", "paramount", "cbs", "bein sports", "dazn"),
        "ksa.1" to listOf("ssc", "fox", "dazn", "shahid", "canal+"),
        "mex.1" to listOf("tudn", "univision", "telemundo", "fox deportes", "espn"),
        "ned.1" to listOf("espn", "ziggo", "bein sports", "dazn", "canal+"),
        "por.1" to listOf("sport tv", "sporttv", "btv", "benfica tv", "goltv", "bein sports", "dazn", "triller"),
        "sco.1" to listOf("sky sports", "paramount", "cbs", "bbc", "premier sports")
    )

    private val broadcasterAliases: Map<String, List<String>> = mapOf(
        "peacock" to listOf("peacock", "epl", "premier league", "nbc"),
        "usa network" to listOf("usa network", "usa hd", "nbc"),
        "espn+" to listOf("espn+", "espn plus", "espn"),
        "paramount+" to listOf("paramount+", "paramount plus", "cbs sports", "ucl"),
        "tnt sports" to listOf("tnt sports", "bt sport"),
        "sky sports" to listOf("sky sports", "sky sport"),
        "bein sports" to listOf("bein sports", "bein sport", "bein"),
        "fs1" to listOf("fs1", "fox sports 1"),
        "fs2" to listOf("fs2", "fox sports 2"),
        "dazn spain" to listOf("dazn spain", "dazn es", "dazn laliga", "es dazn", "spain dazn"),
        "mycanal" to listOf("mycanal", "canal+ foot", "canal+ sport", "fr canal+"),
        "sportdigital fussball" to listOf("sportdigital"),
        "sportdigital1+" to listOf("sportdigital"),
        "magentasport 2" to listOf("magenta sport 2", "magentasport 2", "magenta sport"),
        "disney+ premium" to listOf("disney+"),
        "sport tv 2" to listOf("sport tv 2", "sporttv 2", "sport tv2", "sporttv2")
    )

    fun buildIndex(channels: List<Channel>): List<IndexedChannel> {
        val list = ArrayList<IndexedChannel>(channels.size)
        for (i in channels.indices) {
            val ch = channels[i]
            val norm = normalizeFast(ch.name)
            val grpLower = ch.groupTitle.lowercase()
            var isSports = false
            for (kw in sportsGroupKeywords) {
                if (grpLower.contains(kw)) {
                    isSports = true
                    break
                }
            }
            list.add(IndexedChannel(ch, norm, isSports))
        }
        return list
    }

    fun findMatchingChannels(
        match: SoccerMatch,
        indexedChannels: List<IndexedChannel>,
        favoriteChannelIds: Set<String> = emptySet(),
        maxResults: Int = 60
    ): List<MatchedChannel> {
        if (indexedChannels.isEmpty()) return emptyList()

        val homeTokens = tokenizeTeam(match.homeTeam) + tokenizeTeam(match.homeShort)
        val awayTokens = tokenizeTeam(match.awayTeam) + tokenizeTeam(match.awayShort)

        val exactNorms = ArrayList<Pair<String, String>>(match.broadcasters.size)
        for (raw in match.broadcasters) {
            val norm = normalizeFast(raw)
            if (norm.length >= 2) {
                exactNorms.add(raw to norm)
            }
        }

        val aliasNorms = ArrayList<Pair<String, String>>()
        for (raw in match.broadcasters) {
            val aliases = broadcasterAliases[raw.lowercase().trim()].orEmpty()
            for (al in aliases) {
                val norm = normalizeFast(al)
                if (norm.length >= 2 && exactNorms.none { it.second == norm }) {
                    aliasNorms.add(raw to norm)
                }
            }
        }

        val knownNorms = if (exactNorms.isEmpty() && aliasNorms.isEmpty()) {
            leagueBroadcasters[match.leagueCode].orEmpty().map { kb ->
                kb to normalizeFast(kb)
            }
        } else {
            emptyList()
        }

        val favRankMap = if (favoriteChannelIds.isEmpty()) emptyMap() else {
            favoriteChannelIds.withIndex().associate { (idx, id) -> id to idx }
        }
        val results = ArrayList<MatchedChannel>(256)

        for (i in indexedChannels.indices) {
            val item = indexedChannels[i]
            val chNorm = item.normName

            var bestScore = 0
            var reason = ""

            var homeHit = false
            for (ht in homeTokens) {
                if (ht.length >= 4 && chNorm.contains(ht)) {
                    homeHit = true
                    break
                }
            }
            var awayHit = false
            for (at in awayTokens) {
                if (at.length >= 4 && chNorm.contains(at)) {
                    awayHit = true
                    break
                }
            }

            if (homeHit && awayHit) {
                bestScore = 150
                reason = "Event Channel (${match.homeShort} vs ${match.awayShort})"
            } else if (homeHit || awayHit) {
                bestScore = 95
                reason = "Team Channel"
            }

            for (j in exactNorms.indices) {
                val (rawB, bNorm) = exactNorms[j]
                if (chNorm.contains(bNorm) && 120 > bestScore) {
                    bestScore = 120
                    reason = "Broadcaster: $rawB"
                }
            }

            if (bestScore < 100) {
                for (j in aliasNorms.indices) {
                    val (rawB, bNorm) = aliasNorms[j]
                    if (chNorm.contains(bNorm) && 85 > bestScore) {
                        bestScore = 85
                        reason = "Broadcaster: $rawB"
                    }
                }
            }

            if (bestScore < 60 && knownNorms.isNotEmpty()) {
                for (j in knownNorms.indices) {
                    val (_, kbNorm) = knownNorms[j]
                    if (chNorm.contains(kbNorm) && 75 > bestScore) {
                        bestScore = 75
                        reason = "${match.leagueName} Broadcaster"
                    }
                }
            }

            if (bestScore > 0) {
                val favRank = favRankMap[item.channel.id]
                val isFav = favRank != null
                val favBonus = if (favRank != null) 100 + (50 - favRank).coerceAtLeast(0) else 0
                val finalScore = bestScore + (if (item.isSportsGroup) 15 else 0) + favBonus
                val finalReason = if (isFav) "★ Favorite • $reason" else reason
                if (finalScore >= 45) {
                    results.add(MatchedChannel(item.channel, finalReason, finalScore))
                }
            }
        }

        if (results.isEmpty()) {
            for (i in indexedChannels.indices) {
                val item = indexedChannels[i]
                if (item.isSportsGroup) {
                    results.add(MatchedChannel(item.channel, "Sports Channel", 20))
                    if (results.size >= maxResults) break
                }
            }
        }

        results.sortWith(compareByDescending<MatchedChannel> { it.score }.thenBy { it.channel.name })

        // Cap per broadcaster reason so one network doesn't crowd out all other broadcasters
        val perReasonCount = HashMap<String, Int>()
        val diversified = ArrayList<MatchedChannel>(maxResults)
        for (mc in results) {
            val count = perReasonCount[mc.matchReason] ?: 0
            if (count < 6) {
                diversified.add(mc)
                perReasonCount[mc.matchReason] = count + 1
                if (diversified.size >= maxResults) break
            }
        }
        return diversified
    }

    private fun expandBroadcasters(raw: List<String>): List<String> {
        val out = linkedSetOf<String>()
        for (b in raw) {
            out.add(b)
            val key = b.lowercase().trim()
            broadcasterAliases[key]?.forEach { out.add(it) }
        }
        return out.toList()
    }

    private fun tokenizeTeam(name: String): List<String> {
        val norm = normalizeFast(name)
        if (norm.isEmpty()) return emptyList()
        return norm.split(' ').filter { it.length >= 3 && it !in stopWords }
    }

    private fun normalizeFast(text: String): String {
        val sb = StringBuilder(text.length)
        var prevSpace = true
        for (i in text.indices) {
            val lower = text[i].lowercaseChar()
            if ((lower in 'a'..'z') || (lower in '0'..'9') || lower == '+') {
                sb.append(lower)
                prevSpace = false
            } else if (!prevSpace) {
                sb.append(' ')
                prevSpace = true
            }
        }
        return sb.toString().trim()
    }
}
