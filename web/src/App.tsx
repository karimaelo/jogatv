import { useEffect, useRef, useState } from "react";
import {
  createUserWithEmailAndPassword,
  onAuthStateChanged,
  sendPasswordResetEmail,
  signInWithEmailAndPassword,
  signInWithPopup,
  signOut,
  type User,
} from "firebase/auth";
import { doc, getDoc, onSnapshot, setDoc } from "firebase/firestore";
import { Tv } from "lucide-react";
import { auth, db, googleProvider } from "@/lib/firebase";
import { SmokeLogin, type SmokeLoginMode, type SmokeLoginProvider } from "@/components/ui/smoke-login";
import { Dashboard, type ChannelCatalog, type CloudProfile } from "@/components/Dashboard";
import { JogaLogo } from "@/components/JogaLogo";

const EMPTY_PROFILE: CloudProfile = {
  email: "",
  updatedAtMs: 0,
  sources: [],
  favoriteLeagues: [],
  favoriteTeams: [],
  favoriteChannels: [],
  favoriteChannelNames: {},
  hiddenGroups: [],
};

function base64UrlToBytes(b64u: string): Uint8Array<ArrayBuffer> {
  const pad = "=".repeat((4 - (b64u.length % 4)) % 4);
  const b64 = (b64u + pad).replace(/-/g, "+").replace(/_/g, "/");
  const bin = atob(b64);
  const out = new Uint8Array(new ArrayBuffer(bin.length));
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function bytesToBase64(bytes: Uint8Array): string {
  let s = "";
  for (let i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
  return btoa(s);
}

function friendlyAuthError(err: unknown): string {
  const code = typeof err === "object" && err && "code" in err ? String((err as { code?: unknown }).code) : "";
  if (code.includes("invalid-credential") || code.includes("wrong-password") || code.includes("user-not-found")) {
    return "Incorrect email or password. Need an account? Tap 'Create an account' below.";
  }
  if (code.includes("email-already-in-use")) {
    return "An account with this email already exists. Switch to Sign in.";
  }
  if (code.includes("weak-password")) {
    return "Please choose a password with at least 6 characters.";
  }
  if (code.includes("invalid-email")) {
    return "Please enter a valid email address.";
  }
  if (code.includes("popup-blocked")) {
    return "Popup was blocked by your browser. Please allow popups and try again.";
  }
  return err instanceof Error ? err.message : "Authentication failed.";
}

export default function App() {
  const [user, setUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [mode, setMode] = useState<SmokeLoginMode>("signin");
  const [profile, setProfile] = useState<CloudProfile>(EMPTY_PROFILE);
  const [catalog, setCatalog] = useState<ChannelCatalog>({ groups: [], channels: [], updatedAtMs: 0 });
  const [loadingCatalog, setLoadingCatalog] = useState(false);
  const [status, setStatus] = useState<{ msg: string; kind: "ok" | "err" | "info" } | null>(null);
  const [pairingCompleted, setPairingCompleted] = useState(false);
  const [linkingTv, setLinkingTv] = useState(false);

  // Capture TV QR pairing params once on initial load: ?code=<32-char>#k=<base64url>
  const pairingRef = useRef<{ code: string; keyB64: string; valid: boolean } | null>(null);
  if (!pairingRef.current) {
    const search = new URLSearchParams(window.location.search);
    const hash = new URLSearchParams(window.location.hash.replace(/^#/, ""));
    const code = (search.get("code") || "").trim().toLowerCase();
    const keyB64 = (hash.get("k") || "").trim();
    const valid = /^[a-z0-9]{24,64}$/.test(code) && keyB64.length >= 32;
    pairingRef.current = { code, keyB64, valid };
  }
  const hasPairingIntent = Boolean(pairingRef.current?.valid) && !pairingCompleted;

  useEffect(() => {
    let profileUnsub: (() => void) | null = null;
    let catalogUnsub: (() => void) | null = null;
    const unsub = onAuthStateChanged(auth, (u) => {
      setUser(u);
      setAuthReady(true);
      if (profileUnsub) {
        profileUnsub();
        profileUnsub = null;
      }
      if (catalogUnsub) {
        catalogUnsub();
        catalogUnsub = null;
      }
      if (!u) {
        setProfile(EMPTY_PROFILE);
        setCatalog({ groups: [], channels: [], updatedAtMs: 0 });
        return;
      }
      const userRef = doc(db, "users", u.uid);
      profileUnsub = onSnapshot(
        userRef,
        (snap) => {
          if (snap.exists()) {
            const d = snap.data();
            setProfile({
              email: d.email || u.email || "",
              updatedAtMs: d.updatedAtMs || 0,
              sources: Array.isArray(d.sources) ? d.sources : [],
              favoriteLeagues: Array.isArray(d.favoriteLeagues) ? d.favoriteLeagues : [],
              favoriteTeams: Array.isArray(d.favoriteTeams) ? d.favoriteTeams : [],
              favoriteChannels: Array.isArray(d.favoriteChannels) ? d.favoriteChannels : [],
              favoriteChannelNames: d.favoriteChannelNames || {},
              hiddenGroups: Array.isArray(d.hiddenGroups) ? d.hiddenGroups : [],
            });
          } else {
            setProfile({ ...EMPTY_PROFILE, email: u.email || "" });
          }
        },
        (err) => {
          setStatus({ msg: "Unable to read cloud profile: " + err.message, kind: "err" });
        },
      );

      // Listen for synced TV channel & group catalog
      const metaRef = doc(db, "users", u.uid, "catalog", "meta");
      catalogUnsub = onSnapshot(
        metaRef,
        async (metaSnap) => {
          if (!metaSnap.exists()) {
            setCatalog({ groups: [], channels: [], updatedAtMs: 0 });
            return;
          }
          const md = metaSnap.data();
          const chunkCount = Number(md.chunkCount || 0);
          const updatedAtMs = Number(md.updatedAtMs || 0);
          let groups: string[] = [];
          try {
            groups = JSON.parse(String(md.groupsJson || "[]"));
          } catch {
            groups = [];
          }
          if (chunkCount <= 0) {
            setCatalog({ groups, channels: [], updatedAtMs });
            return;
          }
          setLoadingCatalog(true);
          try {
            const chunkSnaps = await Promise.all(
              Array.from({ length: chunkCount }, (_, i) => getDoc(doc(db, "users", u.uid, "catalog", `chunk_${i}`))),
            );
            const allChannels: { id: string; name: string; groupIdx: number }[] = [];
            for (const snap of chunkSnaps) {
              if (!snap.exists()) continue;
              const raw = String(snap.data().itemsJson || "[]");
              const parsed = JSON.parse(raw) as [string, string, number][];
              for (const row of parsed) {
                if (Array.isArray(row) && row.length >= 3) {
                  allChannels.push({ id: String(row[0]), name: String(row[1]), groupIdx: Number(row[2]) });
                }
              }
            }
            setCatalog({ groups, channels: allChannels, updatedAtMs });
          } catch {
            // Keep prior catalog if transient read fails
          } finally {
            setLoadingCatalog(false);
          }
        },
        () => {
          // Ignore if catalog doesn't exist yet
        },
      );
    });
    return () => {
      if (profileUnsub) profileUnsub();
      if (catalogUnsub) catalogUnsub();
      unsub();
    };
  }, []);

  const handleFormSubmit = async ({ email, password }: { email: string; password: string }) => {
    setStatus(null);
    try {
      if (mode === "signup") {
        await createUserWithEmailAndPassword(auth, email, password);
        setStatus({ msg: "Account created! Welcome to JogaTV.", kind: "ok" });
      } else {
        await signInWithEmailAndPassword(auth, email, password);
      }
    } catch (err) {
      setStatus({ msg: friendlyAuthError(err), kind: "err" });
    }
  };

  const handleProviderSignIn = async (provider: SmokeLoginProvider) => {
    setStatus(null);
    if (provider !== "google") return;
    try {
      await signInWithPopup(auth, googleProvider);
    } catch (err) {
      const code = typeof err === "object" && err && "code" in err ? String((err as { code?: unknown }).code) : "";
      if (!code.includes("popup-closed-by-user") && !code.includes("cancelled-popup-request")) {
        setStatus({ msg: friendlyAuthError(err), kind: "err" });
      }
    }
  };

  const handleForgotPassword = async (email: string) => {
    if (!email.trim()) {
      setStatus({ msg: "Enter your email address first, then click Forgot?.", kind: "info" });
      return;
    }
    try {
      await sendPasswordResetEmail(auth, email.trim());
      setStatus({ msg: `Password reset email sent to ${email.trim()}.`, kind: "ok" });
    } catch (err) {
      setStatus({ msg: friendlyAuthError(err), kind: "err" });
    }
  };

  const handleApproveTv = async () => {
    const p = pairingRef.current;
    if (!user || !p || !p.valid || pairingCompleted) return;
    setLinkingTv(true);
    try {
      const keyBytes = base64UrlToBytes(p.keyB64);
      const cryptoKey = await crypto.subtle.importKey("raw", keyBytes, { name: "AES-GCM" }, false, ["encrypt"]);
      const iv = crypto.getRandomValues(new Uint8Array(12));
      const payload = JSON.stringify({
        refreshToken: user.refreshToken,
        email: user.email || "",
        uid: user.uid,
      });
      const encrypted = await crypto.subtle.encrypt(
        { name: "AES-GCM", iv },
        cryptoKey,
        new TextEncoder().encode(payload),
      );
      await setDoc(doc(db, "tv_pairings", p.code), {
        uid: user.uid,
        ciphertext: bytesToBase64(new Uint8Array(encrypted)),
        iv: bytesToBase64(iv),
        expiresAtMs: Date.now() + 5 * 60 * 1000,
      });
      p.keyB64 = "";
      p.valid = false;
      window.history.replaceState(null, "", window.location.pathname);
      setPairingCompleted(true);
      setStatus({ msg: "TV linked! Check your TV screen — syncing now.", kind: "ok" });
    } catch (err) {
      setStatus({ msg: "Could not link TV: " + (err instanceof Error ? err.message : String(err)), kind: "err" });
    } finally {
      setLinkingTv(false);
    }
  };

  const handleSaveProfile = async (next: CloudProfile, okMessage?: string) => {
    if (!user) return;
    const clean: CloudProfile = {
      email: user.email || "",
      updatedAtMs: Date.now(),
      sources: Array.isArray(next.sources) ? next.sources : [],
      favoriteLeagues: Array.from(new Set(next.favoriteLeagues)).sort(),
      favoriteTeams: Array.from(new Set(next.favoriteTeams)).sort(),
      favoriteChannels: Array.from(new Set(next.favoriteChannels)),
      favoriteChannelNames: next.favoriteChannelNames || {},
      hiddenGroups: Array.from(new Set(next.hiddenGroups || [])).sort(),
    };
    try {
      await setDoc(doc(db, "users", user.uid), clean);
      if (okMessage) setStatus({ msg: okMessage, kind: "ok" });
    } catch (err) {
      setStatus({ msg: "Sync error: " + (err instanceof Error ? err.message : String(err)), kind: "err" });
    }
  };

  if (!authReady) {
    return (
      <div className="grid min-h-dvh place-items-center bg-[#0c0d0c] text-[#ecede8]">
        <div className="flex items-center gap-3">
          <JogaLogo size={36} />
          <span className="text-lg font-bold tracking-tight">
            Joga<span className="text-[#9dff3a]">TV</span>
          </span>
        </div>
      </div>
    );
  }

  if (!user) {
    const bannerNode = (
      <div className="space-y-2.5">
        {hasPairingIntent && (
          <div className="flex items-center gap-2.5 rounded-[14px] border border-[var(--accent)]/50 bg-[var(--accent)]/10 px-3.5 py-2.5 text-[13px] font-medium">
            <Tv className="size-4 shrink-0 text-[var(--accent)]" />
            <span>Sign in to link your JogaTV device automatically.</span>
          </div>
        )}
        {status && (
          <div
            role="status"
            className={
              status.kind === "err"
                ? "rounded-[14px] border border-red-500/40 bg-red-500/10 px-3.5 py-2.5 text-[13px] text-red-300"
                : status.kind === "ok"
                  ? "rounded-[14px] border border-[var(--accent)]/40 bg-[var(--accent)]/10 px-3.5 py-2.5 text-[13px]"
                  : "rounded-[14px] border border-sky-400/40 bg-sky-400/10 px-3.5 py-2.5 text-[13px] text-sky-200"
            }
          >
            {status.msg}
          </div>
        )}
      </div>
    );

    return (
      <SmokeLogin
        brand={
          <span className="inline-flex items-center gap-2.5">
            <JogaLogo size={28} />
            <span className="text-[16px] font-bold tracking-[-0.02em]">
              Joga<span className="text-[var(--accent)]">TV</span>
            </span>
          </span>
        }
        taglineTitle="Matchday, synced everywhere."
        taglineSubtitle="Manage playlists, favorite leagues, teams, and channels across all your TVs."
        mode={mode}
        providers={["google"]}
        statusBanner={hasPairingIntent || status ? bannerNode : undefined}
        onSubmit={handleFormSubmit}
        onProviderSignIn={handleProviderSignIn}
        onForgotPassword={handleForgotPassword}
        onToggleMode={() => {
          setMode((m) => (m === "signin" ? "signup" : "signin"));
          setStatus(null);
        }}
        footer="Works with Google or any email address (Outlook, iCloud, Yahoo, custom domain)."
      />
    );
  }

  return (
    <Dashboard
      email={user.email || ""}
      profile={profile}
      catalog={catalog}
      loadingCatalog={loadingCatalog}
      status={status}
      hasPairingIntent={hasPairingIntent}
      pairingCompleted={pairingCompleted}
      linkingTv={linkingTv}
      onApproveTv={handleApproveTv}
      onSaveProfile={handleSaveProfile}
      onSignOut={async () => {
        await signOut(auth);
        setStatus({ msg: "Signed out.", kind: "info" });
      }}
    />
  );
}
