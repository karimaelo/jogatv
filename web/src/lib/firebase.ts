import { initializeApp } from "firebase/app";
import { getAuth, GoogleAuthProvider } from "firebase/auth";
import { getFirestore } from "firebase/firestore";

const firebaseConfig = {
  projectId: "jogatv-sync",
  appId: "1:59552905637:web:fce49c5179db67630b104c",
  storageBucket: "jogatv-sync.firebasestorage.app",
  apiKey: "AIzaSyAdUZLvpVcqZMYEDDTcTGdjkvQ8zFzYHwk",
  authDomain: "jogatv-sync.firebaseapp.com",
  messagingSenderId: "59552905637",
};

export const app = initializeApp(firebaseConfig);
export const auth = getAuth(app);
export const db = getFirestore(app);
export const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: "select_account" });
