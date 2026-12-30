import { useEffect, useMemo, useState, type FormEvent } from "react";
import { motion } from "motion/react";
import { CheckCircle2, Eye, EyeOff, FolderOpen, GripVertical, LoaderCircle, LogOut, Plus, Radio, Search, Shield, Star, Trash2, Trophy, Tv, X } from "lucide-react";
import { JogaLogo } from "./JogaLogo";
import { cn } from "@/lib/utils";

export type CatalogChannel = {
  id: string;
  name: string;
  groupIdx: number;
};

export type ChannelCatalog = {
  groups: string[];
  channels: CatalogChannel[];
  updatedAtMs: number;
};

export type PlaylistSource = {
  id: string;
  name: string;
  type: "XTREAM" | "M3U";
  serverUrl: string;
  username: string;
  password: string;
  m3uUrl: string;
  lastSyncedMs: number;
  channelCount: number;
};

export type CloudProfile = {
  email: string;
  updatedAtMs: number;
  sources: PlaylistSource[];
  favoriteLeagues: string[];
  favoriteTeams: string[];
  favoriteChannels: string[];
  favoriteChannelNames: Record<string, string>;
  hiddenGroups: string[];
};

const DEFAULT_LEAGUES = [
  "English Premier League",
  "UEFA Champions League",
  "UEFA Europa League",
  "UEFA Conference League",
  "Spanish LALIGA",
  "Italian Serie A",
  "German Bundesliga",
  "French Ligue 1",
  "English League Championship",
  "English FA Cup",
  "English Carabao Cup",
  "Portuguese Primeira Liga",
  "Dutch Eredivisie",
  "Saudi Pro League",
  "MLS",
  "Scottish Premiership",
  "Mexican Liga BBVA MX",
  "Egyptian Premier League",
];

const POPULAR_TEAMS = [
  "Arsenal", "Aston Villa", "Bournemouth", "Brentford", "Brighton & Hove Albion",
  "Chelsea", "Crystal Palace", "Everton", "Fulham", "Liverpool",
  "Manchester City", "Manchester United", "Newcastle United", "Nottingham Forest",
  "Tottenham Hotspur", "West Ham United", "Wolverhampton Wanderers",
  "Real Madrid", "Barcelona", "Atlético Madrid", "Athletic Club", "Real Sociedad", "Villarreal", "Sevilla",
  "Inter Milan", "AC Milan", "Juventus", "Napoli", "AS Roma", "Lazio", "Atalanta", "Fiorentina", "Como",
  "Bayern Munich", "Borussia Dortmund", "Bayer Leverkusen", "RB Leipzig", "Eintracht Frankfurt",
  "Paris Saint-Germain", "Marseille", "Lyon", "Monaco", "Lille",
  "Benfica", "FC Porto", "Sporting CP", "Ajax", "PSV Eindhoven", "Feyenoord",
  "Celtic", "Rangers", "Al-Hilal", "Al-Nassr", "Al-Ittihad", "Al-Ahli",
  "Inter Miami", "LAFC", "LA Galaxy", "Al Ahly", "Zamalek", "Boca Juniors", "River Plate", "Flamengo",
];

type DashboardProps = {
  email: string;
  profile: CloudProfile;
  catalog: ChannelCatalog;
  loadingCatalog: boolean;
  status: { msg: string; kind: "ok" | "err" | "info" } | null;
  hasPairingIntent: boolean;
  pairingCompleted: boolean;
  linkingTv: boolean;
  onApproveTv: () => void;
  onSaveProfile: (next: CloudProfile, okMessage?: string) => Promise<void>;
  onSignOut: () => void;
};

const inputCls =
  "mt-1.5 h-11 w-full rounded-[12px] border border-[#262925] bg-[#161816] px-3.5 text-[14px] text-[#ecede8] outline-none transition-colors placeholder:text-[#8d908a]/60 focus:border-[#9dff3a]";

export function Dashboard({
  email,
  profile,
  catalog,
  loadingCatalog,
  status,
  hasPairingIntent,
  pairingCompleted,
  linkingTv,
  onApproveTv,
  onSaveProfile,
  onSignOut,
}: DashboardProps) {
  const [xtName, setXtName] = useState("");
  const [xtUrl, setXtUrl] = useState("");
  const [xtUser, setXtUser] = useState("");
  const [xtPass, setXtPass] = useState("");

  const [m3uName, setM3uName] = useState("");
  const [m3uUrl, setM3uUrl] = useState("");
  const [teamQuery, setTeamQuery] = useState("");

  const [chQuery, setChQuery] = useState("");
  const [selectedGroupIdx, setSelectedGroupIdx] = useState<number>(0);
  const [groupFilter, setGroupFilter] = useState("");
  const [groupVisFilter, setGroupVisFilter] = useState<"all" | "visible" | "hidden">("all");
  const [visibleLimit, setVisibleLimit] = useState(80);
  const [orderedFavs, setOrderedFavs] = useState<string[]>(profile.favoriteChannels);
  const [draggingId, setDraggingId] = useState<string | null>(null);
  const [dropTarget, setDropTarget] = useState<{ id: string; side: "before" | "after" } | null>(null);

  useEffect(() => {
    setOrderedFavs(profile.favoriteChannels);
  }, [profile.favoriteChannels]);

  const handleDropOnTarget = (targetId: string, side: "before" | "after") => {
    const fromId = draggingId;
    setDraggingId(null);
    setDropTarget(null);
    if (!fromId || fromId === targetId) return;

    const next = orderedFavs.filter((id) => id !== fromId);
    const targetIdx = next.indexOf(targetId);
    if (targetIdx < 0) return;
    const insertIdx = side === "after" ? targetIdx + 1 : targetIdx;
    next.splice(insertIdx, 0, fromId);

    const changed = next.some((id, idx) => id !== orderedFavs[idx]);
    if (changed) {
      setOrderedFavs(next);
      onSaveProfile({ ...profile, favoriteChannels: next }, "Updated favorite channel order.");
    }
  };

  const favChannelSet = useMemo(() => new Set(profile.favoriteChannels), [profile.favoriteChannels]);
  const hiddenGroupSet = useMemo(() => new Set(profile.hiddenGroups || []), [profile.hiddenGroups]);

  const toggleGroupHidden = (groupName: string) => {
    const isHidden = hiddenGroupSet.has(groupName);
    const next = isHidden
      ? (profile.hiddenGroups || []).filter((g) => g !== groupName)
      : [...(profile.hiddenGroups || []), groupName];
    onSaveProfile(
      { ...profile, hiddenGroups: next },
      isHidden ? `Unhid group '${groupName}' on TV.` : `Hid group '${groupName}' on TV.`,
    );
  };

  const groupCounts = useMemo(() => {
    const counts = new Array<number>(catalog.groups.length).fill(0);
    for (const ch of catalog.channels) {
      if (ch.groupIdx >= 0 && ch.groupIdx < counts.length) counts[ch.groupIdx]++;
    }
    return counts;
  }, [catalog]);

  const filteredGroups = useMemo(() => {
    const q = groupFilter.trim().toLowerCase();
    return catalog.groups
      .map((name, idx) => ({ name, idx, count: groupCounts[idx] || 0, hidden: hiddenGroupSet.has(name) }))
      .filter((g) => {
        if (q && !g.name.toLowerCase().includes(q)) return false;
        if (groupVisFilter === "visible" && g.hidden) return false;
        if (groupVisFilter === "hidden" && !g.hidden) return false;
        return true;
      });
  }, [catalog.groups, groupCounts, groupFilter, groupVisFilter, hiddenGroupSet]);

  const displayedChannels = useMemo(() => {
    const q = chQuery.trim().toLowerCase();
    if (q) {
      const favHits: CatalogChannel[] = [];
      const otherHits: CatalogChannel[] = [];
      for (const ch of catalog.channels) {
        const gName = catalog.groups[ch.groupIdx] || "";
        if (ch.name.toLowerCase().includes(q) || gName.toLowerCase().includes(q)) {
          if (favChannelSet.has(ch.id)) favHits.push(ch);
          else otherHits.push(ch);
          if (favHits.length + otherHits.length >= 250) break;
        }
      }
      return [...favHits, ...otherHits];
    }
    return catalog.channels.filter((ch) => ch.groupIdx === selectedGroupIdx);
  }, [catalog, chQuery, selectedGroupIdx, favChannelSet]);

  const toggleChannelFavorite = (chId: string, chName: string) => {
    const nextNames = { ...(profile.favoriteChannelNames || {}) };
    let nextIds: string[];
    if (favChannelSet.has(chId)) {
      nextIds = profile.favoriteChannels.filter((id) => id !== chId);
      delete nextNames[chId];
    } else {
      nextIds = [...profile.favoriteChannels, chId];
      nextNames[chId] = chName;
    }
    onSaveProfile({
      ...profile,
      favoriteChannels: nextIds,
      favoriteChannelNames: nextNames,
    });
  };

  const handleAddXtream = async (e: FormEvent) => {
    e.preventDefault();
    let cleanUrl = xtUrl.trim().replace(/\/+$/, "");
    if (!cleanUrl || !xtUser.trim() || !xtPass.trim()) return;
    if (!/^https?:\/\//i.test(cleanUrl)) cleanUrl = "http://" + cleanUrl;
    const name = xtName.trim() || cleanUrl.replace(/^https?:\/\//i, "");
    const nextSrc: PlaylistSource = {
      id: crypto.randomUUID(),
      name,
      type: "XTREAM",
      serverUrl: cleanUrl,
      username: xtUser.trim(),
      password: xtPass.trim(),
      m3uUrl: "",
      lastSyncedMs: 0,
      channelCount: 0,
    };
    await onSaveProfile({ ...profile, sources: [...profile.sources, nextSrc] }, `Saved Xtream '${name}' to cloud.`);
    setXtName("");
    setXtUrl("");
    setXtUser("");
    setXtPass("");
  };

  const handleAddM3u = async (e: FormEvent) => {
    e.preventDefault();
    const cleanUrl = m3uUrl.trim();
    if (!cleanUrl) return;
    const name = m3uName.trim() || "M3U Playlist";
    const nextSrc: PlaylistSource = {
      id: crypto.randomUUID(),
      name,
      type: "M3U",
      serverUrl: "",
      username: "",
      password: "",
      m3uUrl: cleanUrl,
      lastSyncedMs: 0,
      channelCount: 0,
    };
    await onSaveProfile({ ...profile, sources: [...profile.sources, nextSrc] }, `Saved M3U '${name}' to cloud.`);
    setM3uName("");
    setM3uUrl("");
  };

  const allLeagues = Array.from(new Set([...DEFAULT_LEAGUES, ...profile.favoriteLeagues])).sort();
  const favLeagueSet = new Set(profile.favoriteLeagues);
  const favTeamSet = new Set(profile.favoriteTeams);
  const teamSuggestions = teamQuery.trim()
    ? POPULAR_TEAMS.filter((t) => t.toLowerCase().includes(teamQuery.trim().toLowerCase())).slice(0, 10)
    : [];

  return (
    <div className="min-h-dvh bg-[#0c0d0c] text-[#ecede8] px-4 py-6 sm:px-6 pb-16">
      <div className="mx-auto max-w-5xl">
        {/* Top Bar */}
        <header className="mb-7 flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <JogaLogo size={40} />
            <div>
              <h1 className="text-xl font-extrabold tracking-tight">
                Joga<span className="text-[#9dff3a]">TV</span>
              </h1>
              <p className="text-xs text-[#8d908a]">Cloud Sync &amp; Global Portal</p>
            </div>
          </div>

          <div className="flex items-center gap-3 rounded-full border border-[#262925] bg-[#121412] py-1.5 pl-4 pr-2 text-sm">
            <span className="max-w-[200px] truncate text-[#ecede8]">{email}</span>
            <button
              type="button"
              onClick={onSignOut}
              className="inline-flex items-center gap-1.5 rounded-full bg-[#1a1c1a] px-3 py-1.5 text-xs font-semibold text-[#ecede8] transition-colors hover:bg-[#262925]"
            >
              <LogOut className="size-3.5" /> Sign out
            </button>
          </div>
        </header>

        {/* Status Toast */}
        {status && (
          <div
            role="status"
            className={cn(
              "mb-5 rounded-[14px] border px-4 py-3 text-sm",
              status.kind === "ok" && "border-[#9dff3a]/40 bg-[#9dff3a]/10 text-[#d9ffad]",
              status.kind === "err" && "border-red-500/40 bg-red-500/10 text-red-200",
              status.kind === "info" && "border-sky-400/40 bg-sky-400/10 text-sky-100",
            )}
          >
            {status.msg}
          </div>
        )}

        {/* TV Pairing Approval Banner */}
        {(hasPairingIntent || pairingCompleted) && (
          <section className="mb-6 rounded-[20px] border border-[#9dff3a]/60 bg-gradient-to-br from-[#9dff3a]/12 via-[#121412] to-[#121412] p-5">
            <div className="flex flex-wrap items-center justify-between gap-4">
              <div className="flex items-start gap-3">
                <div className="grid size-10 shrink-0 place-items-center rounded-xl bg-[#9dff3a]/15 text-[#9dff3a]">
                  {pairingCompleted ? <CheckCircle2 className="size-5" /> : <Tv className="size-5" />}
                </div>
                <div>
                  <h2 className="text-base font-bold text-[#ecede8]">
                    {pairingCompleted ? "TV Linked Successfully" : "Link Your JogaTV Device"}
                  </h2>
                  <p className="mt-0.5 text-sm text-[#8d908a]">
                    {pairingCompleted
                      ? "Check your TV screen — it is signing in and syncing your playlists & favorites now."
                      : `Signed in as ${email}. Approve below to link your TV securely.`}
                  </p>
                </div>
              </div>
              {!pairingCompleted && (
                <button
                  type="button"
                  disabled={linkingTv}
                  onClick={onApproveTv}
                  className="inline-flex h-11 items-center justify-center rounded-[12px] bg-[#9dff3a] px-5 text-sm font-bold text-[#0c0d0c] transition-opacity hover:opacity-90 disabled:opacity-60"
                >
                  {linkingTv ? "Linking TV..." : "Approve & Link TV Now"}
                </button>
              )}
            </div>
          </section>
        )}

        {/* Playlists Grid */}
        <div className="grid gap-5 md:grid-cols-2">
          <section className="rounded-[20px] border border-[#262925] bg-[#121412] p-5">
            <h2 className="mb-3 flex items-center gap-2 text-base font-bold">
              <Radio className="size-4 text-[#9dff3a]" /> Add Xtream Codes Source
            </h2>
            <form onSubmit={handleAddXtream} className="space-y-3">
              <div>
                <label htmlFor="xt-name" className="text-xs font-medium text-[#8d908a]">Name (optional)</label>
                <input id="xt-name" value={xtName} onChange={(e) => setXtName(e.target.value)} placeholder="My IPTV" className={inputCls} />
              </div>
              <div>
                <label htmlFor="xt-url" className="text-xs font-medium text-[#8d908a]">Server URL</label>
                <input id="xt-url" type="url" required value={xtUrl} onChange={(e) => setXtUrl(e.target.value)} placeholder="http://server-address.com:port" className={inputCls} />
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label htmlFor="xt-user" className="text-xs font-medium text-[#8d908a]">Username</label>
                  <input id="xt-user" required spellCheck={false} value={xtUser} onChange={(e) => setXtUser(e.target.value)} className={inputCls} />
                </div>
                <div>
                  <label htmlFor="xt-pass" className="text-xs font-medium text-[#8d908a]">Password</label>
                  <input id="xt-pass" type="password" required value={xtPass} onChange={(e) => setXtPass(e.target.value)} className={inputCls} />
                </div>
              </div>
              <button
                type="submit"
                className="inline-flex h-11 w-full items-center justify-center gap-2 rounded-[12px] bg-[#9dff3a] text-sm font-bold text-[#0c0d0c] transition-opacity hover:opacity-90"
              >
                <Plus className="size-4" /> Save Xtream to Cloud
              </button>
            </form>
          </section>

          <section className="rounded-[20px] border border-[#262925] bg-[#121412] p-5">
            <h2 className="mb-3 flex items-center gap-2 text-base font-bold">
              <Radio className="size-4 text-[#9dff3a]" /> Add M3U / M3U8 Playlist
            </h2>
            <form onSubmit={handleAddM3u} className="space-y-3">
              <div>
                <label htmlFor="m3u-name" className="text-xs font-medium text-[#8d908a]">Name (optional)</label>
                <input id="m3u-name" value={m3uName} onChange={(e) => setM3uName(e.target.value)} placeholder="Sports M3U" className={inputCls} />
              </div>
              <div>
                <label htmlFor="m3u-url" className="text-xs font-medium text-[#8d908a]">Playlist URL</label>
                <input id="m3u-url" type="url" required value={m3uUrl} onChange={(e) => setM3uUrl(e.target.value)} placeholder="https://example.com/playlist.m3u8" className={inputCls} />
              </div>
              <button
                type="submit"
                className="inline-flex h-11 w-full items-center justify-center gap-2 rounded-[12px] bg-[#9dff3a] text-sm font-bold text-[#0c0d0c] transition-opacity hover:opacity-90"
              >
                <Plus className="size-4" /> Save M3U to Cloud
              </button>
            </form>

            <div className="mt-6 border-t border-[#262925] pt-4">
              <h3 className="mb-2.5 text-sm font-bold text-[#ecede8]">Synced Playlists ({profile.sources.length})</h3>
              {profile.sources.length === 0 ? (
                <p className="text-xs text-[#8d908a]">No playlists synced yet.</p>
              ) : (
                <div className="space-y-2">
                  {profile.sources.map((src) => (
                    <div
                      key={src.id}
                      className="flex items-center justify-between gap-3 rounded-[12px] border border-[#262925] bg-[#161816] px-3.5 py-2.5"
                    >
                      <div className="min-w-0">
                        <div className="truncate text-sm font-semibold">{src.name || "Playlist"}</div>
                        <div className="truncate text-xs text-[#8d908a]">
                          {src.type === "XTREAM" ? `XTREAM • ${src.serverUrl}` : `M3U • ${src.m3uUrl}`}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() =>
                          onSaveProfile(
                            { ...profile, sources: profile.sources.filter((s) => s.id !== src.id) },
                            `Removed '${src.name}'.`,
                          )
                        }
                        aria-label={`Remove ${src.name}`}
                        className="inline-flex shrink-0 items-center gap-1 rounded-lg border border-red-500/30 bg-red-500/10 px-2.5 py-1.5 text-xs font-semibold text-red-200 hover:bg-red-500/20"
                      >
                        <Trash2 className="size-3.5" /> Remove
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </section>
        </div>

        {/* Favorite Leagues */}
        <section className="mt-5 rounded-[20px] border border-[#262925] bg-[#121412] p-5">
          <h2 className="flex items-center gap-2 text-base font-bold">
            <Trophy className="size-4 text-[#9dff3a]" /> Favorite Leagues ({profile.favoriteLeagues.length})
          </h2>
          <p className="mt-1 text-xs text-[#8d908a]">Tap to star or unstar — syncs automatically to every TV.</p>
          <div className="mt-3.5 flex flex-wrap gap-2">
            {allLeagues.map((lg) => {
              const active = favLeagueSet.has(lg);
              return (
                <button
                  key={lg}
                  type="button"
                  onClick={() => {
                    const next = new Set(profile.favoriteLeagues);
                    if (next.has(lg)) next.delete(lg);
                    else next.add(lg);
                    onSaveProfile({ ...profile, favoriteLeagues: Array.from(next).sort() });
                  }}
                  className={cn(
                    "rounded-full border px-3.5 py-1.5 text-xs font-semibold transition-colors",
                    active
                      ? "border-[#9dff3a] bg-[#9dff3a]/15 text-[#d9ffad]"
                      : "border-[#262925] bg-[#161816] text-[#ecede8] hover:border-[#8d908a]/50",
                  )}
                >
                  {active ? "★ " : "☆ "}
                  {lg}
                </button>
              );
            })}
          </div>
        </section>

        {/* Favorite Teams */}
        <section className="mt-5 rounded-[20px] border border-[#262925] bg-[#121412] p-5">
          <h2 className="flex items-center gap-2 text-base font-bold">
            <Shield className="size-4 text-[#9dff3a]" /> Favorite Teams ({profile.favoriteTeams.length})
          </h2>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const val = teamQuery.trim();
              if (!val) return;
              const next = Array.from(new Set([...profile.favoriteTeams, val])).sort();
              onSaveProfile({ ...profile, favoriteTeams: next });
              setTeamQuery("");
            }}
            className="mt-3 flex gap-2"
          >
            <input
              type="text"
              value={teamQuery}
              onChange={(e) => setTeamQuery(e.target.value)}
              placeholder="Start typing a club (e.g. Inter, Arsenal, Real Madrid...)"
              className={cn(inputCls, "mt-0 flex-1")}
            />
            <button
              type="submit"
              className="inline-flex h-11 shrink-0 items-center rounded-[12px] bg-[#9dff3a] px-4 text-sm font-bold text-[#0c0d0c]"
            >
              Add Team
            </button>
          </form>

          {teamSuggestions.length > 0 && (
            <div className="mt-2.5 flex flex-wrap gap-2">
              {teamSuggestions.map((tm) => {
                const isFav = favTeamSet.has(tm);
                return (
                  <button
                    key={tm}
                    type="button"
                    onClick={() => {
                      const next = new Set(profile.favoriteTeams);
                      if (next.has(tm)) next.delete(tm);
                      else next.add(tm);
                      onSaveProfile({ ...profile, favoriteTeams: Array.from(next).sort() });
                      setTeamQuery("");
                    }}
                    className={cn(
                      "rounded-full border px-3 py-1 text-xs font-semibold",
                      isFav
                        ? "border-[#9dff3a] bg-[#9dff3a]/15 text-[#d9ffad]"
                        : "border-[#262925] bg-[#161816] text-[#ecede8]",
                    )}
                  >
                    {isFav ? "★ " : "+ "}
                    {tm}
                  </button>
                );
              })}
            </div>
          )}

          <div className="mt-3.5 flex flex-wrap gap-2">
            {[...profile.favoriteTeams].sort().map((tm) => (
              <button
                key={tm}
                type="button"
                onClick={() =>
                  onSaveProfile({
                    ...profile,
                    favoriteTeams: profile.favoriteTeams.filter((t) => t !== tm),
                  })
                }
                className="rounded-full border border-[#9dff3a] bg-[#9dff3a]/15 px-3.5 py-1.5 text-xs font-semibold text-[#d9ffad]"
              >
                ★ {tm} ✕
              </button>
            ))}
          </div>
        </section>

        {/* Favorite Channels + Full Synced Channel & Group Browser */}
        <section className="mt-5 rounded-[20px] border border-[#262925] bg-[#121412] p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="flex items-center gap-2 text-base font-bold">
                <Star className="size-4 text-amber-400" /> Favorite Channels ({orderedFavs.length})
              </h2>
              {orderedFavs.length > 1 && (
                <p className="mt-0.5 text-xs text-[#8d908a]">
                  Drag &amp; drop to reorder — your TVs display Favorites in this exact order.
                </p>
              )}
            </div>
            {catalog.channels.length > 0 && (
              <span className="text-xs text-[#8d908a]">
                {catalog.channels.length.toLocaleString()} channels in {catalog.groups.length} groups synced from TV
              </span>
            )}
          </div>

          <div
            className="mt-3 flex flex-wrap gap-2.5"
            onDragLeave={(e) => {
              if (!e.currentTarget.contains(e.relatedTarget as Node | null)) {
                setDropTarget(null);
              }
            }}
          >
            {orderedFavs.length === 0 ? (
              <span className="text-xs text-[#8d908a]">No favorite channels yet — star any channel below.</span>
            ) : (
              orderedFavs.map((chId, index) => {
                const label = profile.favoriteChannelNames?.[chId] || chId;
                const isDragging = draggingId === chId;
                const showBeforeBar = dropTarget?.id === chId && dropTarget.side === "before" && !isDragging;
                const showAfterBar = dropTarget?.id === chId && dropTarget.side === "after" && !isDragging;
                return (
                  <motion.div
                    key={chId}
                    layout={!draggingId}
                    transition={{ type: "spring", stiffness: 460, damping: 34 }}
                    draggable
                    onDragStart={(e) => {
                      setDraggingId(chId);
                      setDropTarget(null);
                      const dt = (e as unknown as DragEvent).dataTransfer;
                      if (dt) {
                        dt.effectAllowed = "move";
                        dt.setData("text/plain", chId);
                      }
                    }}
                    onDragOver={(e) => {
                      e.preventDefault();
                      if (!draggingId || draggingId === chId) {
                        setDropTarget(null);
                        return;
                      }
                      const rect = e.currentTarget.getBoundingClientRect();
                      const side = e.clientX < rect.left + rect.width / 2 ? "before" : "after";
                      if (dropTarget?.id !== chId || dropTarget.side !== side) {
                        setDropTarget({ id: chId, side });
                      }
                    }}
                    onDrop={(e) => {
                      e.preventDefault();
                      const rect = e.currentTarget.getBoundingClientRect();
                      const side = e.clientX < rect.left + rect.width / 2 ? "before" : "after";
                      handleDropOnTarget(chId, side);
                    }}
                    onDragEnd={() => {
                      setDraggingId(null);
                      setDropTarget(null);
                    }}
                    className={cn(
                      "relative inline-flex select-none items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-semibold transition-colors",
                      "cursor-grab active:cursor-grabbing",
                      isDragging
                        ? "border-dashed border-[#9dff3a]/70 bg-[#9dff3a]/10 text-[#8d908a] opacity-45"
                        : showBeforeBar || showAfterBar
                          ? "border-[#9dff3a]/70 bg-amber-400/18 text-amber-100"
                          : "border-amber-400/50 bg-amber-400/10 text-amber-200 hover:border-amber-300 hover:bg-amber-400/18",
                    )}
                  >
                    {showBeforeBar && (
                      <span
                        aria-hidden="true"
                        className="pointer-events-none absolute -left-[7px] top-1 bottom-1 w-[3px] rounded-full bg-[#9dff3a] shadow-[0_0_8px_#9dff3a]"
                      />
                    )}
                    {showAfterBar && (
                      <span
                        aria-hidden="true"
                        className="pointer-events-none absolute -right-[7px] top-1 bottom-1 w-[3px] rounded-full bg-[#9dff3a] shadow-[0_0_8px_#9dff3a]"
                      />
                    )}
                    <GripVertical className="size-3.5 shrink-0 text-amber-300/70" />
                    <span className="rounded-full bg-amber-400/20 px-1.5 py-0.2 text-[10px] font-bold text-amber-300">
                      {index + 1}
                    </span>
                    <span className="max-w-[210px] truncate">{label}</span>
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        toggleChannelFavorite(chId, label);
                      }}
                      aria-label={`Remove ${label}`}
                      className="ml-0.5 grid size-4 place-items-center rounded-full text-amber-200/80 transition-colors hover:bg-amber-400/30 hover:text-white"
                    >
                      <X className="size-3" />
                    </button>
                  </motion.div>
                );
              })
            )}
          </div>

          {/* Interactive Channel & Group Browser */}
          <div className="mt-5 border-t border-[#262925] pt-5">
            {loadingCatalog ? (
              <div className="flex items-center gap-2.5 text-sm text-[#8d908a]">
                <LoaderCircle className="size-4 animate-spin text-[#9dff3a]" />
                Loading synced channel groups...
              </div>
            ) : catalog.channels.length === 0 ? (
              <p className="text-xs text-[#8d908a]">
                Once your TV (v1.0.10+) signs in or clicks <strong className="text-[#ecede8]">Sync Now</strong> in Settings,
                all of your Xtream/M3U channel groups will appear right here so you can browse and star channels from anywhere!
              </p>
            ) : (
              <>
                <div className="relative">
                  <Search className="pointer-events-none absolute left-3.5 top-1/2 size-4 -translate-y-1/2 text-[#8d908a]" />
                  <input
                    type="text"
                    value={chQuery}
                    onChange={(e) => {
                      setChQuery(e.target.value);
                      setVisibleLimit(80);
                    }}
                    placeholder={`Search all ${catalog.channels.length.toLocaleString()} channels or groups (e.g. beIN, Sky, TNT, USA)...`}
                    className={cn(inputCls, "mt-0 pl-10")}
                  />
                </div>

                <div className="mt-4 grid gap-4 md:grid-cols-[290px_1fr]">
                  {/* Left: Channel Groups with Hide/Unhide Controls */}
                  <div className="rounded-[14px] border border-[#262925] bg-[#0c0d0c] p-3">
                    <div className="mb-2 flex items-center justify-between gap-2">
                      <span className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-[#8d908a]">
                        <FolderOpen className="size-3.5 text-[#9dff3a]" /> Groups ({catalog.groups.length})
                      </span>
                      {hiddenGroupSet.size > 0 && (
                        <button
                          type="button"
                          onClick={() => onSaveProfile({ ...profile, hiddenGroups: [] }, "All channel groups are now visible on TV.")}
                          className="text-[11px] font-semibold text-[#9dff3a] hover:underline"
                        >
                          Show all
                        </button>
                      )}
                    </div>
                    <p className="mb-2.5 text-[11px] leading-relaxed text-[#8d908a]">
                      Click the eye icon to hide a group from TV browsing. Search &amp; match broadcasters still find its channels.
                    </p>
                    <input
                      type="text"
                      value={groupFilter}
                      onChange={(e) => setGroupFilter(e.target.value)}
                      placeholder="Filter groups..."
                      className="mb-2 h-9 w-full rounded-lg border border-[#262925] bg-[#161816] px-3 text-xs text-[#ecede8] outline-none focus:border-[#9dff3a]"
                    />
                    <div className="mb-2.5 grid grid-cols-3 gap-1 rounded-lg bg-[#121412] p-1 text-[11px]">
                      {(
                        [
                          ["all", `All (${catalog.groups.length})`],
                          ["visible", `Shown (${Math.max(0, catalog.groups.length - hiddenGroupSet.size)})`],
                          ["hidden", `Hidden (${hiddenGroupSet.size})`],
                        ] as const
                      ).map(([key, lbl]) => (
                        <button
                          key={key}
                          type="button"
                          onClick={() => setGroupVisFilter(key)}
                          className={cn(
                            "rounded-md py-1 font-semibold transition-colors",
                            groupVisFilter === key
                              ? "bg-[#9dff3a]/20 text-[#d9ffad]"
                              : "text-[#8d908a] hover:text-[#ecede8]",
                          )}
                        >
                          {lbl}
                        </button>
                      ))}
                    </div>
                    <div className="max-h-[380px] space-y-1 overflow-y-auto pr-1">
                      {filteredGroups.map((g) => {
                        const active = !chQuery.trim() && g.idx === selectedGroupIdx;
                        return (
                          <div
                            key={g.idx}
                            className={cn(
                              "flex w-full items-center gap-1 rounded-lg pr-1 transition-colors",
                              active
                                ? "bg-[#9dff3a]/15"
                                : g.hidden
                                  ? "bg-[#121412]/60 hover:bg-[#1a1c1a]"
                                  : "hover:bg-[#1a1c1a]",
                            )}
                          >
                            <button
                              type="button"
                              onClick={() => {
                                setSelectedGroupIdx(g.idx);
                                setChQuery("");
                                setVisibleLimit(80);
                              }}
                              className={cn(
                                "flex min-w-0 flex-1 items-center justify-between gap-2 px-2.5 py-2 text-left text-xs font-medium",
                                active
                                  ? "font-bold text-[#d9ffad]"
                                  : g.hidden
                                    ? "text-[#8d908a] line-through decoration-[#8d908a]/60"
                                    : "text-[#ecede8]",
                              )}
                            >
                              <span className="truncate">{g.name}</span>
                              <span className={cn("shrink-0 text-[11px]", active ? "text-[#9dff3a]" : "text-[#8d908a]")}>
                                {g.count}
                              </span>
                            </button>
                            <button
                              type="button"
                              onClick={() => toggleGroupHidden(g.name)}
                              title={g.hidden ? "Unhide group on TV" : "Hide group on TV"}
                              aria-label={g.hidden ? `Unhide ${g.name}` : `Hide ${g.name}`}
                              className={cn(
                                "grid size-7 shrink-0 place-items-center rounded-md transition-colors",
                                g.hidden
                                  ? "bg-amber-400/15 text-amber-300 hover:bg-amber-400/25"
                                  : "text-[#8d908a] hover:bg-[#262925] hover:text-[#ecede8]",
                              )}
                            >
                              {g.hidden ? <EyeOff className="size-3.5" /> : <Eye className="size-3.5" />}
                            </button>
                          </div>
                        );
                      })}
                      {filteredGroups.length === 0 && (
                        <p className="py-4 text-center text-xs text-[#8d908a]">No groups match this filter.</p>
                      )}
                    </div>
                  </div>

                  {/* Right: Channels in Selected Group or Search Results */}
                  <div className="rounded-[14px] border border-[#262925] bg-[#0c0d0c] p-3">
                    <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2">
                      <span className="truncate text-xs font-bold text-[#9dff3a]">
                        {chQuery.trim()
                          ? `Search Results (${displayedChannels.length})`
                          : `${catalog.groups[selectedGroupIdx] || "Channels"} (${displayedChannels.length})`}
                      </span>
                      {!chQuery.trim() && catalog.groups[selectedGroupIdx] && (
                        <button
                          type="button"
                          onClick={() => toggleGroupHidden(catalog.groups[selectedGroupIdx])}
                          className={cn(
                            "inline-flex items-center gap-1.5 rounded-lg border px-2.5 py-1 text-[11px] font-semibold transition-colors",
                            hiddenGroupSet.has(catalog.groups[selectedGroupIdx])
                              ? "border-amber-400/50 bg-amber-400/15 text-amber-200 hover:bg-amber-400/25"
                              : "border-[#262925] bg-[#161816] text-[#8d908a] hover:border-[#9dff3a]/50 hover:text-[#ecede8]",
                          )}
                        >
                          {hiddenGroupSet.has(catalog.groups[selectedGroupIdx]) ? (
                            <>
                              <EyeOff className="size-3.5" /> Hidden on TV • Unhide
                            </>
                          ) : (
                            <>
                              <Eye className="size-3.5" /> Hide Group on TV
                            </>
                          )}
                        </button>
                      )}
                    </div>
                    <div className="max-h-[420px] space-y-1.5 overflow-y-auto pr-1">
                      {displayedChannels.slice(0, visibleLimit).map((ch) => {
                        const isFav = favChannelSet.has(ch.id);
                        const grpName = catalog.groups[ch.groupIdx] || "";
                        const grpHidden = hiddenGroupSet.has(grpName);
                        return (
                          <div
                            key={ch.id}
                            className={cn(
                              "flex items-center justify-between gap-3 rounded-lg border px-3 py-2",
                              isFav
                                ? "border-amber-400/40 bg-amber-400/8"
                                : "border-[#262925] bg-[#121412]",
                            )}
                          >
                            <div className="min-w-0">
                              <div className="truncate text-sm font-medium text-[#ecede8]">{ch.name}</div>
                              {chQuery.trim() && grpName && (
                                <div className="flex items-center gap-1.5 truncate text-[11px] text-[#8d908a]">
                                  <span className="truncate">{grpName}</span>
                                  {grpHidden && (
                                    <span className="shrink-0 rounded bg-amber-400/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-300">
                                      Hidden group
                                    </span>
                                  )}
                                </div>
                              )}
                            </div>
                            <button
                              type="button"
                              onClick={() => toggleChannelFavorite(ch.id, ch.name)}
                              aria-label={isFav ? `Unfavorite ${ch.name}` : `Favorite ${ch.name}`}
                              className={cn(
                                "inline-flex shrink-0 items-center gap-1 rounded-lg border px-2.5 py-1.5 text-xs font-semibold transition-colors",
                                isFav
                                  ? "border-amber-400/60 bg-amber-400/15 text-amber-200 hover:bg-amber-400/25"
                                  : "border-[#262925] bg-[#161816] text-[#8d908a] hover:border-[#9dff3a]/50 hover:text-[#ecede8]",
                              )}
                            >
                              <Star className={cn("size-3.5", isFav && "fill-amber-400 text-amber-400")} />
                              {isFav ? "Starred" : "Favorite"}
                            </button>
                          </div>
                        );
                      })}
                      {displayedChannels.length > visibleLimit && (
                        <button
                          type="button"
                          onClick={() => setVisibleLimit((n) => n + 100)}
                          className="mt-2 w-full rounded-lg border border-[#262925] bg-[#161816] py-2 text-xs font-semibold text-[#ecede8] hover:border-[#9dff3a]"
                        >
                          Show more ({displayedChannels.length - visibleLimit} remaining)
                        </button>
                      )}
                      {displayedChannels.length === 0 && (
                        <p className="py-6 text-center text-xs text-[#8d908a]">No channels found.</p>
                      )}
                    </div>
                  </div>
                </div>
              </>
            )}
          </div>
        </section>
      </div>
    </div>
  );
}
