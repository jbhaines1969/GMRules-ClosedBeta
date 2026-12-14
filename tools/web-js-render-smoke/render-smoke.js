#!/usr/bin/env node
// Headless render smoke test for the Character Generator screens.
//
// Why: app.js wraps most of each screen in try/catch, so a runtime fault is
// reported to the user instead of crashing the page, and no test notices. The
// Point Buy scope fault was one of these. This script loads app.js in a stubbed
// browser, feeds each screen a stubbed API response and DOM, and fails when a
// screen reports an error or renders nothing.
//
// Usage, from the repo root:
//   node tools/web-js-render-smoke/render-smoke.js [--app path/to/app.js]
//
// No dependencies beyond Node itself.
//
// What it does not do: it does not check layout, copy, or events. It shows that
// each screen builds its markup from a representative response without a throw.

const fs = require("fs");
const path = require("path");
const vm = require("vm");
const { webcrypto } = require("crypto");

const repoRoot = path.resolve(__dirname, "../..");

function resolveAppPath() {
  const flagIndex = process.argv.indexOf("--app");
  if (flagIndex >= 0 && process.argv[flagIndex + 1]) {
    return path.resolve(process.cwd(), process.argv[flagIndex + 1]);
  }
  return path.join(repoRoot, "gmrules-builder", "src", "main", "resources", "web", "app.js");
}

function fakeElement(tagName) {
  const element = {
    tagName: String(tagName || "div").toUpperCase(),
    id: "",
    innerHTML: "",
    textContent: "",
    value: "",
    checked: false,
    disabled: false,
    readOnly: false,
    hidden: false,
    selectedIndex: 0,
    options: [],
    children: [],
    files: [],
    style: {
      setProperty() {},
      removeProperty() {
        return "";
      },
      getPropertyValue() {
        return "";
      }
    },
    dataset: {},
    classList: {
      add() {},
      remove() {},
      toggle() {},
      contains() {
        return false;
      }
    },
    addEventListener() {},
    removeEventListener() {},
    dispatchEvent() {
      return true;
    },
    appendChild(child) {
      this.children.push(child);
      return child;
    },
    removeChild(child) {
      return child;
    },
    remove() {},
    setAttribute() {},
    removeAttribute() {},
    getAttribute() {
      return "";
    },
    hasAttribute() {
      return false;
    },
    insertAdjacentHTML(_position, markup) {
      this.innerHTML += String(markup || "");
    },
    insertAdjacentElement() {
      return null;
    },
    insertAdjacentText(_position, text) {
      this.textContent += String(text || "");
    },
    replaceChildren() {},
    before() {},
    after() {},
    replaceWith() {},
    querySelector() {
      return fakeElement("div");
    },
    querySelectorAll() {
      return [];
    },
    closest() {
      return null;
    },
    focus() {},
    blur() {},
    select() {},
    click() {},
    scrollIntoView() {},
    scrollTo() {},
    contains() {
      return false;
    },
    getBoundingClientRect() {
      return { top: 0, left: 0, width: 0, height: 0 };
    },
    offsetWidth: 0,
    offsetHeight: 0
  };
  element.parentNode = null;
  return element;
}

function createDom() {
  const elements = new Map();
  const document = {
    getElementById(id) {
      const key = String(id);
      if (!elements.has(key)) {
        const element = fakeElement("div");
        element.id = key;
        elements.set(key, element);
      }
      return elements.get(key);
    },
    querySelector() {
      return fakeElement("div");
    },
    querySelectorAll() {
      return [];
    },
    createElement(tag) {
      return fakeElement(tag);
    },
    createTextNode(text) {
      return { textContent: String(text) };
    },
    addEventListener() {},
    removeEventListener() {},
    body: fakeElement("body"),
    head: fakeElement("head"),
    documentElement: fakeElement("html"),
    activeElement: null,
    cookie: "",
    title: "smoke"
  };
  return { document, elements };
}

function response(payload) {
  const body = JSON.stringify(payload === undefined ? {} : payload);
  return {
    ok: true,
    status: 200,
    statusText: "OK",
    headers: {
      get() {
        return "application/json";
      }
    },
    async text() {
      return body;
    },
    async json() {
      return JSON.parse(body);
    }
  };
}

const attributeMethod = {
  assignByCategory: true,
  categoryAssignmentMode: "creator",
  categoryPointConfigurationComplete: true,
  basePoints: 10,
  baseAttributeValue: 10,
  minimumPointsToSpend: 0,
  pointCosts: [],
  attributeGenerationOptions: [
    {
      id: "option-standard",
      name: "Standard",
      steps: [
        { methodType: "standard_array", applicationMode: "set" },
        { methodType: "point_buy", applicationMode: "add" }
      ]
    },
    {
      id: "option-hybrid",
      name: "Hybrid",
      steps: [
        { methodType: "standard_array", applicationMode: "set" },
        { methodType: "dice_rolling", applicationMode: "choose" }
      ]
    }
  ],
  attributeCategories: [
    { key: "physical", displayName: "Physical" },
    { key: "mental", displayName: "Mental" }
  ],
  categoryPointRules: [{ attributeCategoryKey: "physical", availablePoints: 6 }],
  categoryPointSlots: [{ id: "slot-1", name: "Pool A", availablePoints: 4 }],
  attributes: [
    { id: "attr-str", name: "Strength", attributeCategoryKey: "physical", minValue: 3, maxValue: 18 },
    { id: "attr-dex", name: "Dexterity", attributeCategoryKey: "physical", minValue: 3, maxValue: 18 },
    { id: "attr-int", name: "Intelligence", attributeCategoryKey: "mental", minValue: 3, maxValue: 18 }
  ],
  description: "Assign scores.",
  usesStandardArray: true,
  usesDiceRolling: false,
  standardArrayValues: [15, 14, 13, 12, 10, 8],
  eliteArrayValues: [16, 15, 14, 13, 12, 10],
  scoreMin: 3,
  scoreMax: 18
};

// Minimal but non-empty responses so each screen renders real markup.
function payloadFor(url) {
  if (url.includes("/chargen/attribute-generation/resolve")) {
    return {
      complete: true,
      pointBuyAllowed: true,
      scores: { "attr-str": 15, "attr-dex": 14, "attr-int": 13 },
      stepResults: {
        0: { "attr-str": 15, "attr-dex": 14, "attr-int": 13 },
        1: { "attr-str": 14, "attr-dex": 13, "attr-int": 12 }
      }
    };
  }
  if (url.includes("/chargen/attribute-generation")) return attributeMethod;
  if (url.includes("/chargen/race-selection")) {
    return {
      options: [
        { id: "race-1", name: "Human", description: "Adaptable.", traits: ["Keen"], skillApplications: [] }
      ]
    };
  }
  if (url.includes("/chargen/background-selection")) {
    return {
      options: [
        {
          id: "background-1",
          name: "Scholar",
          description: "Studied.",
          backgroundSkillIds: ["skill-1"],
          startingSkillPoints: 2,
          startingMoney: 10
        }
      ]
    };
  }
  if (url.endsWith("/classes")) {
    return { classes: [{ id: "class-1", name: "Fighter", description: "Front line." }] };
  }
  if (url.endsWith("/backgrounds")) {
    return {
      backgrounds: [
        { id: "background-1", name: "Scholar", backgroundSkillIds: ["skill-1"], startingSkillPoints: 2 }
      ]
    };
  }
  if (url.endsWith("/skills")) {
    return {
      skills: [
        { id: "skill-1", name: "Athletics", description: "Climb and swim.", category: "Physical" }
      ]
    };
  }
  if (url.endsWith("/spells")) {
    return { spells: [{ id: "spell-1", name: "Light", level: 0, school: "Evocation", description: "Glow." }] };
  }
  if (url.endsWith("/equipment")) {
    return { equipment: [{ id: "equip-1", name: "Rope", weight: 5, description: "Hemp." }] };
  }
  if (url.endsWith("/weapons")) {
    return { weapons: [{ id: "weapon-1", name: "Sword", damage: "1d8", description: "Blade." }] };
  }
  if (url.endsWith("/armor")) {
    return { armor: [{ id: "armor-1", name: "Leather", armorClass: 12, description: "Hide." }] };
  }
  return {};
}

function createContext(appSource) {
  const { document, elements } = createDom();
  const recordedErrors = [];
  const requested = [];

  const storage = new Map();
  const localStorage = {
    getItem(key) {
      return storage.has(String(key)) ? storage.get(String(key)) : null;
    },
    setItem(key, value) {
      storage.set(String(key), String(value));
    },
    removeItem(key) {
      storage.delete(String(key));
    },
    clear() {
      storage.clear();
    }
  };

  class NoopObserver {
    observe() {}
    unobserve() {}
    disconnect() {}
    takeRecords() {
      return [];
    }
  }

  const context = {
    document,
    MutationObserver: NoopObserver,
    IntersectionObserver: NoopObserver,
    ResizeObserver: NoopObserver,
    EventSource: class EventSource {
      addEventListener() {}
      close() {}
    },
    Image: class Image {
      constructor() {
        this.src = "";
        this.alt = "";
      }
      addEventListener() {}
    },
    localStorage,
    sessionStorage: localStorage,
    console,
    crypto: webcrypto,
    setTimeout,
    clearTimeout,
    setInterval,
    clearInterval,
    queueMicrotask,
    requestAnimationFrame(callback) {
      return setTimeout(callback, 0);
    },
    cancelAnimationFrame(handle) {
      clearTimeout(handle);
    },
    URL,
    URLSearchParams,
    Blob: class Blob {},
    FormData: class FormData {},
    navigator: { userAgent: "node-smoke", language: "en" },
    addEventListener() {},
    removeEventListener() {},
    dispatchEvent() {
      return true;
    },
    scrollTo() {},
    scrollBy() {},
    open() {
      return null;
    },
    innerWidth: 1280,
    innerHeight: 800,
    devicePixelRatio: 1,
    location: {
      href: "http://localhost/",
      origin: "http://localhost",
      pathname: "/",
      search: "",
      hash: "",
      assign() {},
      replace() {},
      reload() {}
    },
    history: { replaceState() {}, pushState() {}, back() {} },
    matchMedia() {
      return { matches: false, addEventListener() {}, removeEventListener() {} };
    },
    alert() {},
    confirm() {
      return true;
    },
    prompt() {
      return "";
    },
    getComputedStyle() {
      return { getPropertyValue() { return ""; } };
    },
    fetch: async (url) => {
      const target = String(url);
      requested.push(target);
      return response(payloadFor(target));
    }
  };
  context.window = context;
  context.globalThis = context;
  context.self = context;

  vm.createContext(context);
  vm.runInContext(appSource, context, { filename: "app.js" });
  // Top-level const/let bindings are not properties of the vm global, so read
  // the shared state object from inside the same script scope.
  vm.runInContext("globalThis.__appState = state;", context, { filename: "expose-state.js" });

  // The screens swallow faults through this function. Record instead of render.
  context.renderCharGenLoadError = (error) => {
    recordedErrors.push(error instanceof Error ? error : new Error(String(error)));
  };

  return { context, elements, recordedErrors, requested, appState: context.__appState };
}

const screens = [
  { name: "renderCharGenIntro", step: "chargen-intro", state: {} },
  { name: "renderCharGenName", step: "chargen-name", state: {} },
  { name: "renderCharGenAttributes", step: "chargen-attrgen", state: {} },
  {
    name: "renderCharGenAttributeAssignment",
    step: "chargen-attr-assign",
    state: {
      chargenAttributeGenerationChoice: "option-standard",
      chargenRolledAttributeValues: [15, 14, 13, 12, 10, 8],
      chargenSelectedArrayType: "standard",
      chargenArrayAssignments: {}
    }
  },
  {
    name: "renderCharGenPointsBuy",
    step: "chargen-points-buy",
    state: {
      chargenAttributeGenerationChoice: "option-standard",
      chargenAttributeScores: { "attr-str": 12, "attr-dex": 12, "attr-int": 12 },
      chargenCategoryPointSlotAssignments: { "slot-1": "physical" }
    }
  },
  {
    name: "renderCharGenAttributeResultChoice",
    step: "chargen-attribute-result-choice",
    state: {
      chargenAttributeGenerationChoice: "option-hybrid",
      chargenAttributeStepResults: {
        0: { "attr-str": 15, "attr-dex": 14, "attr-int": 13 },
        1: { "attr-str": 14, "attr-dex": 13, "attr-int": 12 }
      }
    }
  },
  { name: "renderCharGenRaces", step: "chargen-races", state: { chargenAttributeScores: { "attr-str": 12 } } },
  { name: "renderCharGenBackgrounds", step: "chargen-backgrounds", state: { chargenRaceId: "race-1" } },
  { name: "renderCharGenClasses", step: "chargen-classes", state: {} },
  {
    name: "renderCharGenSkills",
    step: "chargen-skills",
    state: { chargenBackgroundId: "background-1", chargenClassId: "class-1" }
  },
  { name: "renderCharGenSpells", step: "chargen-spells", state: { chargenClassId: "class-1" } },
  { name: "renderCharGenEquipment", step: "chargen-equipment", state: {} },
  { name: "renderCharGenWeapons", step: "chargen-weapons", state: {} },
  { name: "renderCharGenArmor", step: "chargen-armor", state: {} }
];

async function runScreen(appSource, screen) {
  const { context, elements, recordedErrors, requested, appState } = createContext(appSource);
  appState.draftId = "draft-smoke";
  Object.assign(appState, screen.state || {});

  const viewElement = elements.get("view");
  const render = context[screen.name];
  if (typeof render !== "function") {
    return { ok: false, reason: "screen function not found" };
  }

  let thrown = null;
  try {
    await render();
  } catch (error) {
    thrown = error;
  }

  if (thrown) {
    return { ok: false, reason: "threw: " + (thrown && thrown.message ? thrown.message : String(thrown)), requested };
  }
  if (recordedErrors.length) {
    return {
      ok: false,
      reason: "reported through renderCharGenLoadError: " + recordedErrors[0].message,
      requested
    };
  }
  // A screen may hand off to another screen without awaiting it. Let that run.
  await new Promise((resolve) => setTimeout(resolve, 0));

  const html = String((elements.get("view") || viewElement || {}).innerHTML || "");
  if (!html.trim()) {
    return { ok: false, reason: "rendered empty markup", requested };
  }
  if (html.includes("Loading...")) {
    // A handoff counts only when the step actually moved away from this screen.
    const movedOn = appState.step && appState.step !== screen.step;
    if (!movedOn) {
      return { ok: false, reason: "stuck on the loading placeholder", requested };
    }
    return { ok: true, requested, redirectedTo: appState.step };
  }
  return { ok: true, requested };
}

async function main() {
  const appPath = resolveAppPath();
  if (!fs.existsSync(appPath)) {
    console.error("app.js not found: " + appPath);
    process.exit(2);
  }
  let appSource = fs.readFileSync(appPath, "utf8");
  // The file boots itself on load. The smoke test drives screens directly.
  const stripped = appSource.replace(/\n\s*boot\(\);\s*$/, "\n");
  if (stripped === appSource) {
    console.error("Could not find the trailing boot() call in " + appPath);
    process.exit(2);
  }
  appSource = stripped;

  console.log("Smoke testing " + path.relative(repoRoot, appPath));
  let failures = 0;
  for (const screen of screens) {
    let result;
    try {
      result = await runScreen(appSource, screen);
    } catch (error) {
      result = { ok: false, reason: "harness error: " + (error && error.message ? error.message : String(error)) };
    }
    if (result.ok) {
      const note = result.redirectedTo ? " (handed off to " + result.redirectedTo + ")" : "";
      console.log("  PASS " + screen.name + note);
    } else {
      failures += 1;
      console.log("  FAIL " + screen.name + ": " + result.reason);
    }
  }

  console.log("\n" + screens.length + " screens, " + (screens.length - failures) + " passed, "
    + failures + " failed");
  process.exit(failures ? 1 : 0);
}

main().catch((error) => {
  console.error("Smoke test crashed: " + (error && error.stack ? error.stack : error));
  process.exit(2);
});
