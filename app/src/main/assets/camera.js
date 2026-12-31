// Taking a picture with the phone's camera. openCamera(use) shows what the
// camera sees and calls use(canvas) with the photo the person keeps. The camera
// is on only while this dialog is open, and nothing is sent anywhere.
"use strict";

const openCamera = (() => {
  const el = id => document.getElementById(id);
  const dlg = el("cam"), video = el("cam-view"), shot = el("cam-shot"), choice = el("cam-pick");
  let stream = null, turn = 0, done = null;

  // The camera last chosen, for phones that have more than one.
  const remembered = () => { try { return localStorage.getItem("camera") || ""; } catch { return ""; } };
  const remember = id => { try { localStorage.setItem("camera", id); } catch {} };

  function stop() {
    turn++; // anything still starting is no longer wanted
    stream?.getTracks().forEach(t => t.stop());
    stream = null; video.srcObject = null;
  }

  // step is "wait", "live", "review" or "error".
  function show(step, note = "") {
    el("cam-note").textContent = note;
    el("cam-frame").hidden = step === "error";
    video.hidden = step === "review";
    shot.hidden = step !== "review";
    el("cam-shoot").hidden = step === "review" || step === "error";
    el("cam-shoot").disabled = step !== "live";
    el("cam-again").hidden = el("cam-use").hidden = step !== "review";
    el("cam-retry").hidden = step !== "error";
    const next = {live: "cam-shoot", review: "cam-use", error: "cam-retry"}[step];
    if (next) el(next).focus();
  }

  function problem(e) {
    switch (e?.name) {
      case "NotAllowedError": case "SecurityError":
        return "The camera is blocked. Allow it in your phone's Settings, under Apps, My Pocket, Permissions, " +
          "Camera. Then try again.";
      case "NotFoundError": case "OverconstrainedError":
        return "No camera was found. Use Choose picture instead.";
      case "NotReadableError": case "AbortError":
        return "The camera would not start. Another app may be using it: close that app and try again.";
      default:
        return "The camera would not start. Try again, or use Choose picture.";
    }
  }

  const open = deviceId => navigator.mediaDevices.getUserMedia({audio: false,
    video: {width: {ideal: 1280}, height: {ideal: 720},
      ...(deviceId ? {deviceId: {exact: deviceId}} : {facingMode: {ideal: "environment"}})}}); // the back camera

  async function start(deviceId) {
    stop();
    const mine = turn;
    show("wait", "Starting the camera. If you are asked to allow it, choose Allow.");
    try {
      let got;
      try { got = await open(deviceId); }
      catch (e) {
        if (!deviceId || !["NotFoundError", "OverconstrainedError"].includes(e.name) || mine !== turn) throw e;
        got = await open(""); // the camera used last time has gone, so take any
      }
      if (mine !== turn) return got.getTracks().forEach(t => t.stop()); // closed while it was starting
      stream = got; video.srcObject = got;
      got.getVideoTracks()[0].onended = () => { // unplugged, or switched off
        if (mine !== turn) return;
        const reviewing = !shot.hidden;
        stop();
        if (!reviewing) show("error", "The camera stopped. Try again.");
      };
      // The frame takes the picture's shape, which is tall on an upright phone.
      video.onresize = () => video.videoWidth && el("cam-frame").style.setProperty("--shape", `${video.videoWidth}/${video.videoHeight}`);
      await video.play();
      if (mine !== turn) return;
      show("live");
      // Cameras have names only once one of them has been allowed.
      const cameras = (await navigator.mediaDevices.enumerateDevices()).filter(d => d.kind === "videoinput");
      if (mine !== turn) return;
      choice.replaceChildren(...cameras.map((c, n) => new Option(c.label || `Camera ${n + 1}`, c.deviceId)));
      choice.value = got.getVideoTracks()[0].getSettings().deviceId;
      el("cam-pick-field").hidden = cameras.length < 2;
    } catch (e) {
      if (mine !== turn) return;
      stop();
      show("error", problem(e));
    }
  }

  el("cam-shoot").onclick = () => {
    if (!video.videoWidth) return;
    shot.width = video.videoWidth; shot.height = video.videoHeight;
    shot.getContext("2d").drawImage(video, 0, 0);
    show("review", "Use this photo, or take another.");
  };
  el("cam-again").onclick = () => stream ? show("live") : start(remembered());
  el("cam-use").onclick = () => { const use = done; dlg.close(); use?.(shot); };
  el("cam-retry").onclick = () => start(remembered());
  el("cam-cancel").onclick = () => dlg.close();
  choice.onchange = () => { remember(choice.value); start(choice.value); };
  dlg.onclose = () => { stop(); done = null; };

  return use => {
    done = use;
    el("cam-pick-field").hidden = true;
    dlg.showModal();
    start(remembered());
  };
})();
