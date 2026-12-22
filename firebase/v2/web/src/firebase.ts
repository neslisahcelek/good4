import { initializeApp } from "firebase/app";
import { initializeAppCheck, ReCaptchaEnterpriseProvider } from "firebase/app-check";
import {
  browserLocalPersistence,
  connectAuthEmulator,
  getAuth,
  setPersistence,
} from "firebase/auth";
import {
  connectFunctionsEmulator,
  getFunctions,
} from "firebase/functions";
import type { Firestore as FirestoreLite } from "firebase/firestore/lite";
import type { Firestore } from "firebase/firestore";

const prodConfig = {
  apiKey: "AIzaSyA9OIJZLXKFyzO5C7GZ5RtrQDAGl44fya4",
  authDomain: "good4tr-v2.firebaseapp.com",
  projectId: "good4tr-v2",
  storageBucket: "good4tr-v2.firebasestorage.app",
  messagingSenderId: "654697131931",
  appId: "1:654697131931:web:ceff2acfa4ff4529603b3e",
};

const testConfig = {
  apiKey: "AIzaSyAGcqwiTREPcdXQKvcxQHJXfs91oKAxcqQ",
  authDomain: "good4tr-test.firebaseapp.com",
  projectId: "good4tr-test",
  storageBucket: "good4tr-test.firebasestorage.app",
  messagingSenderId: "449563145023",
  appId: "1:449563145023:web:cdd45ccf124bcfd819d98a",
};

const isTestProject = import.meta.env.VITE_FIREBASE_PROJECT === "test" || import.meta.env.VITE_FIREBASE_PROJECT === "staging";

/**
 * Prod domains served by good4tr-v2 Firebase Hosting, which also serves /__/auth/handler.
 * Using the page's own domain as authDomain keeps the Google sign-in handler same-origin,
 * so redirect sign-in survives Safari's third-party storage blocking.
 */
const SAME_ORIGIN_AUTH_HOSTS = ["good4tr.com", "panel.good4tr.com"];
const currentHost = typeof window === "undefined" ? "" : window.location.hostname;
export const authHandlerIsSameOrigin = !isTestProject && SAME_ORIGIN_AUTH_HOSTS.includes(currentHost);
const firebaseConfig = isTestProject
  ? testConfig
  : { ...prodConfig, authDomain: authHandlerIsSameOrigin ? currentHost : prodConfig.authDomain };

const useFirebaseEmulators = import.meta.env.VITE_USE_FIREBASE_EMULATORS === "true";
const app = initializeApp(useFirebaseEmulators ? { apiKey: "demo-api-key", projectId: "demo-good4-v2", appId: "1:123456789:web:demo", authDomain: "localhost" } : firebaseConfig);

if (!useFirebaseEmulators && !isTestProject) {
  // Configure App Check before Auth, Functions, or Firestore can issue requests.
  if (import.meta.env.DEV) {
    self.FIREBASE_APPCHECK_DEBUG_TOKEN = true;
  }
  initializeAppCheck(app, {
    provider: new ReCaptchaEnterpriseProvider("6LdG2r0tAAAAAIOzRvZPbhrWE4m-Q4CBQGO-b4zO"),
    isTokenAutoRefreshEnabled: true,
  });
}

export const auth = getAuth(app);
export const functions = getFunctions(app, "europe-west1");
let firestorePromise: Promise<FirestoreLite> | null = null;

export function getFirestoreDb(): Promise<FirestoreLite> {
  if (!firestorePromise) {
    firestorePromise = import("firebase/firestore/lite").then(({ connectFirestoreEmulator, getFirestore }) => {
      const database = getFirestore(app);
      if (useFirebaseEmulators) {
        connectFirestoreEmulator(database, "127.0.0.1", 8285);
      }
      return database;
    });
  }
  return firestorePromise;
}

let realtimeDbPromise: Promise<Firestore> | null = null;
export function getRealtimeFirestoreDb(): Promise<Firestore> {
  if (!realtimeDbPromise) {
    realtimeDbPromise = import("firebase/firestore").then(({ connectFirestoreEmulator, getFirestore }) => {
      const db = getFirestore(app);
      if (useFirebaseEmulators) {
        connectFirestoreEmulator(db, "127.0.0.1", 8285);
      }
      return db;
    });
  }
  return realtimeDbPromise;
}

void setPersistence(auth, browserLocalPersistence);

if (useFirebaseEmulators) {
  connectAuthEmulator(auth, "http://127.0.0.1:9199", { disableWarnings: true });
  connectFunctionsEmulator(functions, "127.0.0.1", 5105);
}
