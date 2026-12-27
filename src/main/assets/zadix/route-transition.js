(() => {
  "use strict";

  const COVER_MS = 115;
  const REVEAL_MS = 145;
  const MAX_SWAP_WAIT_MS = 900;

  let overlay = null;
  let blade = null;
  let running = false;
  let currentToken = null;
  let inertedElements = [];

  const wait = (ms) => new Promise((resolve) => window.setTimeout(resolve, ms));
  const nextFrame = () => new Promise((resolve) => window.requestAnimationFrame(resolve));
  const reduceMotion = () => window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  function ensureOverlay() {
    if (overlay && overlay.isConnected) return overlay;

    overlay = document.createElement("div");
    overlay.className = "pf-route-mask";
    overlay.setAttribute("aria-hidden", "true");

    blade = document.createElement("span");
    blade.className = "pf-route-mask__blade";
    overlay.append(blade);

    const host = document.querySelector(".shell") || document.body;
    host.append(overlay);
    return overlay;
  }

  function blockScroll(event) {
    event.preventDefault();
  }

  function setInteractionBlocked(blocked) {
    if (!overlay) return;
    if (blocked) {
      overlay.addEventListener("wheel", blockScroll, { passive: false });
      overlay.addEventListener("touchmove", blockScroll, { passive: false });
    } else {
      overlay.removeEventListener("wheel", blockScroll);
      overlay.removeEventListener("touchmove", blockScroll);
    }
  }

  function setContentInert(blocked) {
    const main = document.getElementById("main");
    if (blocked) {
      inertedElements = [];
      if (main && !main.hasAttribute("inert")) {
        main.setAttribute("inert", "");
        inertedElements.push(main);
      }
      return;
    }
    for (const el of inertedElements) el.removeAttribute("inert");
    inertedElements = [];
  }

  function timeoutError() {
    const error = new Error(
      `PersonalFrontendTransition.play: swap did not settle within ${MAX_SWAP_WAIT_MS}ms`
    );
    error.name = "TransitionTimeoutError";
    return error;
  }

  async function settleSwap(result, controller) {
    let timer = null;
    try {
      return await Promise.race([
        Promise.resolve(result),
        new Promise((resolve, reject) => {
          timer = window.setTimeout(() => {
            controller.abort();
            reject(timeoutError());
          }, MAX_SWAP_WAIT_MS);
        })
      ]);
    } finally {
      if (timer !== null) window.clearTimeout(timer);
    }
  }

  async function runSwap(swap, context, controller) {
    const result = swap(context);
    if (result && typeof result.then === "function") {
      await settleSwap(result, controller);
    }
    return result;
  }

  function focus(target) {
    const element = typeof target === "string" ? document.querySelector(target) : target;
    if (!(element instanceof HTMLElement)) return false;
    if (!element.hasAttribute("tabindex")) element.setAttribute("tabindex", "-1");
    window.requestAnimationFrame(() => element.focus({ preventScroll: true }));
    return true;
  }

  async function play(swap, options = {}) {
    if (typeof swap !== "function") {
      throw new TypeError("PersonalFrontendTransition.play requires a swap callback");
    }
    if (running) return false;

    const dir = options.direction === -1 ? -1 : 1;
    const token = Symbol("pf-route-token");
    const controller = new AbortController();
    const context = Object.freeze({
      signal: controller.signal,
      isCurrent: () => currentToken === token && !controller.signal.aborted
    });
    currentToken = token;

    if (reduceMotion()) {
      running = true;
      try {
        await runSwap(swap, context, controller);
      } finally {
        if (currentToken === token) currentToken = null;
        running = false;
      }
      return true;
    }

    running = true;
    let mask = null;
    let swapError = null;

    try {
      mask = ensureOverlay();
      mask.classList.remove("is-active", "is-covering", "is-leaving");
      mask.dataset.dir = String(dir);
      void mask.offsetWidth;
      mask.classList.add("is-active");
      setInteractionBlocked(true);
      setContentInert(true);

      await nextFrame();
      mask.classList.add("is-covering");
      await wait(COVER_MS);

      try {
        await runSwap(swap, context, controller);
      } catch (error) {
        swapError = error;
      }

      mask.classList.remove("is-covering");
      mask.classList.add("is-leaving");
      await wait(REVEAL_MS);
    } finally {
      if (mask) mask.classList.remove("is-active", "is-covering", "is-leaving");
      setInteractionBlocked(false);
      setContentInert(false);
      if (currentToken === token) currentToken = null;
      running = false;
    }

    if (swapError) throw swapError;
    return true;
  }

  window.PersonalFrontendTransition = Object.freeze({
    play,
    focus,
    isRunning: () => running
  });
})();
