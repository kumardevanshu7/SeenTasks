import { doc, onSnapshot, serverTimestamp, setDoc } from "firebase/firestore";
import { db } from "./firebase";

export const SEP_1HR_SETTING_ID = "sep1hr";
export const SEP_1HR_APK_URL = "/apk/seen-1hr.apk";

export const SEP_1HR_APP_META = {
  name: "Seen 1hr",
  packageName: "com.arigatolabs.seen1hr",
  version: "1.7.1",
  fileName: "seen-1hr.apk",
  localPath: "apk/seen-1hr.apk",
};

const HASH_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";

function sep1HrDoc(uid) {
  return doc(db, "users", uid, "settings", SEP_1HR_SETTING_ID);
}

/** Generate a readable, high-entropy pairing hash (prefix `st1hr_`). */
export function generatePairingHash(length = 32) {
  const bytes = new Uint8Array(length);
  crypto.getRandomValues(bytes);
  let out = "st1hr_";
  for (let i = 0; i < bytes.length; i += 1) {
    out += HASH_ALPHABET[bytes[i] % HASH_ALPHABET.length];
  }
  return out;
}

/** Compute lowercase SHA-256 hex digest using Web Crypto. */
export async function sha256Hex(value) {
  const encoded = new TextEncoder().encode(String(value || ""));
  const buf = await crypto.subtle.digest("SHA-256", encoded);
  return Array.from(new Uint8Array(buf))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

/** Mask raw hash for display/storage while keeping prefix & suffix identifiable. */
export function maskPairingHash(hash) {
  const s = String(hash || "").trim();
  if (s.length <= 14) return s;
  return `${s.slice(0, 10)}••••••••${s.slice(-6)}`;
}

function encodeBase64UrlUtf8(text) {
  const bytes = new TextEncoder().encode(text);
  let binary = "";
  for (let i = 0; i < bytes.length; i += 1) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

/** Subscribe to `/users/{uid}/settings/sep1hr` metadata in real time. */
export function listenSep1HrConfig(uid, onData, onError) {
  if (!uid) return () => {};
  return onSnapshot(
    sep1HrDoc(uid),
    (snap) => {
      if (!snap.exists()) {
        onData(null);
        return;
      }
      onData(snap.data() || null);
    },
    (err) => {
      console.warn("Sep 1 hr config listener error:", err);
      onError?.(err);
    }
  );
}

/**
 * Rotate/create a new hash value in Firestore (`SHA-256` digest only) and return
 * an ephemeral QR payload & copyable pairing code bound to the user's Firebase session.
 */
export async function createSep1HrPairing(user, existingConfig = null) {
  if (!user?.uid) {
    throw new Error("Sign in to SeenTasks first to create a QR pairing hash.");
  }

  // Ensure auth session & refreshToken are alive before embedding in QR.
  await user.getIdToken(true);
  const refreshToken = user.refreshToken;
  if (!refreshToken) {
    throw new Error("Refresh token unavailable. Please sign out and sign in again once.");
  }

  const hash = generatePairingHash();
  const activeHashDigest = await sha256Hex(hash);
  const hashPreview = maskPairingHash(hash);
  const nowIso = new Date().toISOString();

  await setDoc(
    sep1HrDoc(user.uid),
    {
      active: true,
      activeHashDigest,
      hashPreview,
      deviceName: existingConfig?.deviceName || null,
      createdAt: existingConfig?.createdAt || nowIso,
      rotatedAt: nowIso,
      lastSyncedAt: existingConfig?.lastSyncedAt || null,
      revokedAt: null,
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );

  const origin =
    typeof window !== "undefined" &&
    window.location?.origin?.startsWith("https://") &&
    !window.location.hostname?.includes("localhost")
      ? window.location.origin
      : "https://seen-tasks.vercel.app";

  const qrPayload = {
    v: 1,
    u: user.uid,
    e: user.email || "",
    n: user.displayName || "",
    h: hash,
    r: refreshToken,
    k: import.meta.env.VITE_FIREBASE_API_KEY,
    p: import.meta.env.VITE_FIREBASE_PROJECT_ID,
    s: origin,
  };
  const qrText = JSON.stringify(qrPayload);
  const pairingCode = `st1hr_pair_${encodeBase64UrlUtf8(qrText)}`;

  return {
    hash,
    activeHashDigest,
    hashPreview,
    qrText,
    pairingCode,
    rotatedAt: nowIso,
  };
}

/** Revoke active mobile hash pairing so paired Android clients sign out cleanly. */
export async function revokeSep1HrPairing(uid) {
  if (!uid) return;
  const nowIso = new Date().toISOString();
  await setDoc(
    sep1HrDoc(uid),
    {
      active: false,
      activeHashDigest: "",
      revokedAt: nowIso,
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}

/** Check whether `/apk/seen-1hr.apk` is genuinely served (not an HTML SPA fallback). */
export async function probeSep1HrApk() {
  try {
    const res = await fetch(SEP_1HR_APK_URL, { method: "HEAD", cache: "no-store" });
    const contentType = (res.headers.get("content-type") || "").toLowerCase();
    const len = Number(res.headers.get("content-length") || 0);
    if (!res.ok || contentType.includes("text/html")) {
      return { available: false, bytes: 0 };
    }
    return { available: true, bytes: Number.isFinite(len) ? len : 0 };
  } catch {
    return { available: false, bytes: 0 };
  }
}
