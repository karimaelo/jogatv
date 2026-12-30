import { useState, type FormEvent } from "react";
import { CheckCircle2, LogOut, Plus, Radio, Shield, Star, Trash2, Trophy, Tv } from "lucide-react";
import { JogaLogo } from "./JogaLogo";
import { cn } from "@/lib/utils";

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

        {/* Favorite Channels */}
        <section className="mt-5 rounded-[20px] border border-[#262925] bg-[#121412] p-5">
          <h2 className="flex items-center gap-2 text-base font-bold">
            <Star className="size-4 text-amber-400" /> Favorite Channels ({profile.favoriteChannels.length})
          </h2>
          <p className="mt-1 text-xs text-[#8d908a]">
            Star channels on any TV (Channels tab or Match Detail) and they sync across all your TVs automatically.
          </p>
          <div className="mt-3.5 flex flex-wrap gap-2">
            {profile.favoriteChannels.length === 0 ? (
              <span className="text-xs text-[#8d908a]">No favorite channels synced yet.</span>
            ) : (
              profile.favoriteChannels.map((chId) => {
                const label = profile.favoriteChannelNames?.[chId] || chId;
                return (
                  <button
                    key={chId}
                    type="button"
                    onClick={() => {
                      const nextNames = { ...(profile.favoriteChannelNames || {}) };
                      delete nextNames[chId];
                      onSaveProfile({
                        ...profile,
                        favoriteChannels: profile.favoriteChannels.filter((id) => id !== chId),
                        favoriteChannelNames: nextNames,
                      });
                    }}
                    className="rounded-full border border-amber-400/50 bg-amber-400/10 px-3.5 py-1.5 text-xs font-semibold text-amber-200"
                  >
                    ★ {label} ✕
                  </button>
                );
              })
            )}
          </div>
        </section>
      </div>
    </div>
  );
}
