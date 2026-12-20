// Le sole parti di Firebase usate dalla web app, impacchettate in docs/vendor/firebase.js
export { initializeApp } from "firebase/app";
export {
  getAuth, onAuthStateChanged, GoogleAuthProvider, signInWithPopup, signInWithCredential, signOut, connectAuthEmulator,
  setPersistence, browserLocalPersistence,
} from "firebase/auth";
export {
  getDatabase, ref, child, get, set, update, remove, push, onValue, off, onChildAdded, onChildChanged,
  onChildRemoved, onDisconnect, runTransaction, serverTimestamp, query, orderByChild, limitToLast,
  limitToFirst, startAt, endAt, connectDatabaseEmulator, goOffline, goOnline,
} from "firebase/database";
