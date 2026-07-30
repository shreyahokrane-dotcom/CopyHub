import { initializeApp } from "https://www.gstatic.com/firebasejs/10.12.5/firebase-app.js";
import { getAuth, signInAnonymously } from "https://www.gstatic.com/firebasejs/10.12.5/firebase-auth.js";
import {
  addDoc,
  collection,
  doc,
  getFirestore,
  limit,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
} from "https://www.gstatic.com/firebasejs/10.12.5/firebase-firestore.js";

const firebaseConfig = {
  apiKey: "AIzaSyAlHOiRNGgRbyIalZOmEJNdXp4vrp4pvvI",
  authDomain: "universal-copy-bb41d.firebaseapp.com",
  projectId: "universal-copy-bb41d",
  storageBucket: "universal-copy-bb41d.firebasestorage.app",
  messagingSenderId: "175584823182",
};

const copyInput = document.querySelector("#copyInput");
const copyButton = document.querySelector("#copyButton");
const pasteButton = document.querySelector("#pasteButton");
const pasteOutput = document.querySelector("#pasteOutput");
const copyMeta = document.querySelector("#copyMeta");
const pasteMeta = document.querySelector("#pasteMeta");
const toast = document.querySelector("#toast");
const roomCodeInput = document.querySelector("#roomCode");
const copyRoomLink = document.querySelector("#copyRoomLink");
const accessCode = document.querySelector("#accessCode");

const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const database = getFirestore(app);
const roomStorageKey = "copyhub-room";
let activeRoom = getInitialRoom();
let unsubscribeClips = null;
let toastTimer;
let latestClip = "";
let currentUser = null;

setRoomDisplay(activeRoom);
copyButton.disabled = true;
pasteButton.disabled = true;
updateRoomUrl(activeRoom, true);

function getInitialRoom() {
  const params = new URLSearchParams(window.location.search);
  const urlRoom = params.get("room");
  const storedRoom = localStorage.getItem(roomStorageKey) || localStorage.getItem("universal-copy-room");

  if (urlRoom) {
    return normalizeRoom(urlRoom);
  }

  if (storedRoom) {
    return normalizeRoom(storedRoom);
  }

  return generateRoomId();
}

function generateRoomId() {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const values = new Uint32Array(6);
  crypto.getRandomValues(values);
  const suffix = Array.from(values, (value) => alphabet[value % alphabet.length]).join("");
  return `CH-${suffix}`;
}

function normalizeRoom(value, fallbackRoom = "") {
  const room = value.toUpperCase().replace(/[^A-Z0-9-]/g, "").slice(0, 12);
  return room || fallbackRoom || generateRoomId();
}

function setRoomDisplay(roomCode) {
  roomCodeInput.value = roomCode;
  accessCode.textContent = roomCode;
}

function updateRoomUrl(roomCode, replace = false) {
  const url = new URL(window.location.href);
  url.searchParams.set("room", roomCode);
  const state = { room: roomCode };

  if (replace) {
    window.history.replaceState(state, "", url);
  } else {
    window.history.pushState(state, "", url);
  }
}

function getRoomLink() {
  const url = new URL(window.location.href);
  url.searchParams.set("room", activeRoom);
  return url.toString();
}

function showToast(message) {
  clearTimeout(toastTimer);
  toast.textContent = message;
  toast.classList.add("show");
  toastTimer = setTimeout(() => toast.classList.remove("show"), 2200);
}

function getSelectedOrTypedText() {
  const selectedText = window.getSelection().toString().trim();
  return selectedText || copyInput.value.trim();
}

function formatClipTime(createdAt) {
  const date = createdAt?.toDate ? createdAt.toDate() : new Date();
  return date.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
}

function renderHistory(clips) {
  pasteOutput.replaceChildren();

  if (clips.length === 0) {
    latestClip = "";
    pasteOutput.textContent = "Waiting for copied text...";
    pasteMeta.textContent = "Listening for clips in this room.";
    return;
  }

  latestClip = clips[0].text;
  const list = document.createElement("div");
  list.className = "history-list";

  clips.forEach((clip) => {
    const item = document.createElement("button");
    item.className = "history-item";
    item.type = "button";
    item.dataset.text = clip.text;

    const text = document.createElement("span");
    text.className = "history-text";
    text.textContent = clip.text;

    const meta = document.createElement("span");
    meta.className = "history-meta";
    meta.textContent = `${clip.device} - ${formatClipTime(clip.createdAt)}`;

    item.append(text, meta);
    list.append(item);
  });

  pasteOutput.append(list);
  pasteMeta.textContent = `${clips.length} history item${clips.length === 1 ? "" : "s"} in this room. Newest is first.`;
}

async function writeClipboard(text) {
  if (!navigator.clipboard || !window.isSecureContext) {
    return false;
  }

  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    return false;
  }
}

function clipsCollection(roomCode) {
  return collection(database, "rooms", roomCode, "clips");
}

async function registerWebDevice(roomCode) {
  await setDoc(doc(database, "rooms", roomCode, "devices", currentUser.uid), {
    name: "Web browser",
    online: true,
    lastSeen: serverTimestamp(),
  });
}

function listenToRoom(roomCode) {
  if (unsubscribeClips) {
    unsubscribeClips();
  }

  copyMeta.textContent = `Ready to share with devices in room ${roomCode}.`;
  pasteMeta.textContent = `Listening for clips in room ${roomCode}.`;

  const latestClips = query(clipsCollection(roomCode), orderBy("createdAt", "desc"), limit(30));
  unsubscribeClips = onSnapshot(
    latestClips,
    (snapshot) => {
      const clips = snapshot.docs
        .map((documentSnapshot) => {
          const data = documentSnapshot.data();
          return {
            id: documentSnapshot.id,
            text: data.text || "",
            createdAt: data.createdAt,
            device: data.device || "Connected device",
          };
        })
        .filter((clip) => clip.text.trim().length > 0);

      renderHistory(clips);
    },
    (error) => {
      showToast(error.message || "Sync failed.");
    },
  );
}

async function connect(roomCode, replaceUrl = false) {
  try {
    activeRoom = normalizeRoom(roomCode);
    setRoomDisplay(activeRoom);
    localStorage.setItem(roomStorageKey, activeRoom);
    localStorage.setItem("universal-copy-room", activeRoom);
    updateRoomUrl(activeRoom, replaceUrl);

    if (!currentUser) {
      const credential = await signInAnonymously(auth);
      currentUser = credential.user;
    }

    await registerWebDevice(activeRoom);
    listenToRoom(activeRoom);
    copyButton.disabled = false;
    pasteButton.disabled = false;
  } catch (error) {
    copyButton.disabled = true;
    pasteButton.disabled = true;
    showToast(error.message || "Could not connect.");
  }
}

copyButton.addEventListener("click", async () => {
  const text = getSelectedOrTypedText();

  if (!text) {
    showToast("Enter or select text before copying.");
    return;
  }

  try {
    await addDoc(clipsCollection(activeRoom), {
      text: text.slice(0, 10000),
      device: "Web browser",
      createdAt: serverTimestamp(),
      senderId: currentUser.uid,
    });

    const copiedToSystem = await writeClipboard(text);
    copyMeta.textContent = copiedToSystem
      ? `Copied locally and shared with room ${activeRoom}.`
      : `Shared with room ${activeRoom}. Clipboard access needs HTTPS or localhost.`;
    showToast("Text copied to CopyHub.");
  } catch (error) {
    showToast(error.message || "Could not copy text.");
  }
});

pasteButton.addEventListener("click", async () => {
  if (!latestClip) {
    showToast("No clip is available yet.");
    return;
  }

  const copiedToSystem = await writeClipboard(latestClip);
  showToast(copiedToSystem ? "Newest history item copied." : "Newest history item is shown.");
});
pasteOutput.addEventListener("click", async (event) => {
  const item = event.target.closest(".history-item");

  if (!item) {
    return;
  }

  const text = item.dataset.text;
  latestClip = text;
  const copiedToSystem = await writeClipboard(text);
  showToast(copiedToSystem ? "History item copied." : "History item selected.");
});

copyRoomLink.addEventListener("click", async () => {
  const copied = await writeClipboard(getRoomLink());
  showToast(copied ? "Room link copied." : getRoomLink());
});

roomCodeInput.addEventListener("input", () => {
  const normalized = normalizeRoom(roomCodeInput.value, "");
  roomCodeInput.value = normalized;
  accessCode.textContent = normalized || activeRoom;
  window.clearTimeout(roomCodeInput.updateTimer);

  if (!normalized) {
    return;
  }

  roomCodeInput.updateTimer = window.setTimeout(() => connect(normalized), 500);
});

window.addEventListener("popstate", () => {
  const params = new URLSearchParams(window.location.search);
  connect(params.get("room") || activeRoom, true);
});

window.addEventListener("beforeunload", () => {
  if (unsubscribeClips) {
    unsubscribeClips();
  }
});

connect(activeRoom, true);
