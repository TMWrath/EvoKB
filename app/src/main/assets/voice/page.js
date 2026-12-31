// node_modules/cactus-needle/dist/errors.js
var NeedleError = class extends Error {
  code;
  name = "NeedleError";
  constructor(code, message, options) {
    super(message, options);
    this.code = code;
  }
};
var ExtractionValidationError = class extends NeedleError {
  name = "ExtractionValidationError";
  constructor(message = "The model returned values that are not grounded in the input.") {
    super("INVALID_RESPONSE", message);
  }
};
function errorMessage(error) {
  return error instanceof Error ? error.message : String(error);
}
function validateText(value, label) {
  if (typeof value !== "string" || value.includes("\0")) throw new NeedleError("INVALID_ARGUMENT", `${label} must be a string without null bytes.`);
}
function validateInteger(value, label, min, max) {
  if (!Number.isSafeInteger(value) || value < min || value > max) throw new NeedleError("INVALID_ARGUMENT", `${label} must be an integer between ${min} and ${max}.`);
  return value;
}

// node_modules/cactus-needle/dist/tools.js
var validators = /* @__PURE__ */ new WeakMap();
async function validateToolInput(definition, input) {
  const validate = validators.get(definition);
  if (validate && (await validate(input)).issues) throw new NeedleError("INVALID_ARGUMENT", "Tool input failed schema validation.");
}
function tool(options) {
  let schema = options.inputSchema;
  let validate;
  if (!schema || typeof schema !== "object") throw new NeedleError("INVALID_ARGUMENT", "inputSchema must be an object schema.");
  if ("~standard" in schema) {
    const standard = schema["~standard"];
    if (standard?.version !== 1 || typeof standard.jsonSchema?.input !== "function") throw new NeedleError("INVALID_ARGUMENT", "Use a Standard JSON Schema library (such as Zod 4.2+) or a plain JSON Schema.");
    try {
      schema = standard.jsonSchema.input({ target: "draft-07" });
      if (standard.validate) validate = standard.validate.bind(standard);
    } catch (cause) {
      throw new NeedleError("INVALID_ARGUMENT", `Cannot convert inputSchema: ${errorMessage(cause)}`, { cause });
    }
  }
  if (schema.type !== "object") throw new NeedleError("INVALID_ARGUMENT", "A tool inputSchema must describe an object.");
  if (options.execute !== void 0 && typeof options.execute !== "function") throw new NeedleError("INVALID_ARGUMENT", "execute must be a function.");
  const definition = Object.freeze({
    inputSchema: schema,
    ...options.description === void 0 ? {} : { description: options.description },
    ...options.triggers === void 0 ? {} : { triggers: options.triggers },
    ...options.execute === void 0 ? {} : { execute: options.execute }
  });
  if (validate) validators.set(definition, validate);
  return definition;
}
function normalizeTools(tools) {
  if (Array.isArray(tools)) return tools;
  if (!tools || typeof tools !== "object") throw new NeedleError("INVALID_ARGUMENT", "tools must be a named tool object or an array of schemas.");
  return Object.entries(tools).map(([name, value]) => {
    if (!value || typeof value !== "object" || !value.inputSchema) throw new NeedleError("INVALID_ARGUMENT", `Tool ${name} needs inputSchema. Use tool({ inputSchema, description }).`);
    return {
      name,
      parameters: value.inputSchema,
      ...value.description === void 0 ? {} : { description: value.description },
      ...value.triggers === void 0 ? {} : { triggers: value.triggers }
    };
  });
}

// node_modules/cactus-needle/dist/vendor/manifest.js
var repository = "Cactus-Compute/needle3";
var revision = "2ae11323dc000f5e70c49f7403efa6af12ba9e67";
var files = {
  "needle.cjs": {
    "path": "wasm/needle.js",
    "size": 63072,
    "sha256": "964681b2a5ec3c4db2f06e45a5b60c8981a7d4ab4cac16ef6bf5b1988657a5f1"
  },
  "needle.wasm": {
    "path": "wasm/needle.wasm",
    "size": 923348,
    "sha256": "c43f48e11f302087250d1e406024956781cd2f02595a5e343b3d7ddd5ef707fa"
  },
  "LICENSE": {
    "path": "LICENSE",
    "size": 11358,
    "sha256": "cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30"
  }
};
var speechModel = {
  "repository": "Cactus-Compute/whistle",
  "revision": "b358ddadd89b7a713b5aa131f23032d3cca1b251",
  "path": "whistle.cact",
  "size": 16919407,
  "sha256": "b6e02f048568ac5d01a2042556c658061e699acbc0aa2a1439f52f3d461dffeb"
};
var model = {
  "path": "needle3.cact",
  "size": 35335380,
  "sha256": "c9d915eca282ed42d1a09b143b592adb4cc6744ffe2d294adf5cfc5548170c38"
};

// node_modules/cactus-needle/dist/runtime/artifacts.js
var DEFAULT_MODEL = Object.freeze({
  name: "needle3",
  revision,
  size: model.size,
  sha256: model.sha256,
  url: `https://huggingface.co/${repository}/resolve/${revision}/${model.path}`
});
var MODEL_FILE = model.path;
var DEFAULT_SPEECH_MODEL = Object.freeze({
  name: "whistle",
  revision: speechModel.revision,
  size: speechModel.size,
  sha256: speechModel.sha256,
  url: `https://huggingface.co/${speechModel.repository}/resolve/${speechModel.revision}/${speechModel.path}`
});
var SPEECH_MODEL_FILE = speechModel.path;
Object.freeze(files["needle.wasm"]);

// node_modules/cactus-needle/dist/runtime/configuration.js
function configuration(options) {
  const system = options.system ?? "";
  validateText(system, "system");
  if (options.stateless !== void 0 && typeof options.stateless !== "boolean") throw new NeedleError("INVALID_ARGUMENT", "stateless must be a boolean.");
  return {
    system,
    toolsJson: serializeTools(options.tools ?? []),
    stateless: options.stateless ?? false,
    bufferSize: validateInteger(options.bufferSize ?? 262144, "bufferSize", 1024, 16777216)
  };
}
function serializeTools(collection) {
  const tools = normalizeTools(collection);
  const names = /* @__PURE__ */ new Set();
  for (const entry of tools) {
    if (!entry || typeof entry !== "object") throw new NeedleError("INVALID_ARGUMENT", "Each tool must be a schema object.");
    const schema = entry && "type" in entry && entry.type === "function" ? entry.function : entry;
    if (!schema || typeof schema !== "object" || !("name" in schema)) throw new NeedleError("INVALID_ARGUMENT", "Each tool must be a schema object.");
    validateText(schema.name, "Tool name");
    if (!schema.name.trim() || names.has(schema.name)) throw new NeedleError("INVALID_ARGUMENT", "Tool names must be nonempty and unique.");
    if (!schema.parameters || typeof schema.parameters !== "object" || Array.isArray(schema.parameters)) throw new NeedleError("INVALID_ARGUMENT", `Tool ${schema.name} must have a parameters schema.`);
    names.add(schema.name);
  }
  try {
    return JSON.stringify(tools, (_key, value) => {
      if (typeof value === "function" || typeof value === "symbol" || typeof value === "number" && !Number.isFinite(value)) throw new Error("Tool definitions must contain JSON values.");
      return value;
    });
  } catch (cause) {
    throw new NeedleError("INVALID_ARGUMENT", `Tools must be JSON-serializable: ${errorMessage(cause)}`, { cause });
  }
}

// node_modules/cactus-needle/dist/runtime/resident.js
var Resident = class {
  load;
  #lifetime = new AbortController();
  #session;
  #tail = Promise.resolve();
  #closing;
  constructor(load2) {
    this.load = load2;
  }
  assertOpen() {
    this.#lifetime.signal.throwIfAborted();
  }
  use(run, signal) {
    if (signal?.aborted) return Promise.reject(signal.reason);
    if (this.#lifetime.signal.aborted) return Promise.reject(this.#lifetime.signal.reason);
    const cancel = () => {
      this.close();
    };
    signal?.addEventListener("abort", cancel, { once: true });
    const stopped = this.#lifetime.signal;
    let rejectClosed;
    const closed = new Promise((_resolve, reject) => {
      rejectClosed = reject;
    });
    const onClose = () => rejectClosed(signal?.aborted ? signal.reason : stopped.reason);
    stopped.addEventListener("abort", onClose, { once: true });
    const operation = this.#tail.then(async () => {
      stopped.throwIfAborted();
      if (!this.#session) this.#session = this.load(stopped).catch((error) => {
        this.#session = void 0;
        throw error;
      });
      const session = await this.#session;
      stopped.throwIfAborted();
      const result = await run(session, stopped);
      stopped.throwIfAborted();
      return result;
    });
    this.#tail = operation.catch(() => {
    });
    return Promise.race([operation, closed]).finally(() => {
      signal?.removeEventListener("abort", cancel);
      stopped.removeEventListener("abort", onClose);
    });
  }
  /** Eager factories return a ready model or dispose of a failed initialization. */
  async ready(signal) {
    try {
      await this.use(async () => {
      }, signal);
      return this;
    } catch (error) {
      await this.close();
      throw error;
    }
  }
  close() {
    if (!this.#closing) {
      this.#lifetime.abort(new NeedleError("CLOSED", "This model session was closed."));
      this.#closing = this.#session?.then((session) => session.close(), () => {
      }) ?? Promise.resolve();
    }
    return this.#closing;
  }
  [Symbol.asyncDispose]() {
    return this.close();
  }
};

// node_modules/cactus-needle/dist/client.js
function strictOption(strict) {
  if (strict !== void 0 && typeof strict !== "boolean") throw new NeedleError("INVALID_ARGUMENT", "strict must be a boolean.");
  return strict ?? true;
}
function checkSuccess(result) {
  if (!result.success) throw new NeedleError("ENGINE_ERROR", result.error ?? "Generation failed.");
}
var Agent = class extends Resident {
  options;
  constructor(load2, options) {
    super(load2);
    this.options = options;
    configuration(options);
  }
  generate(options) {
    return this.use(async (session) => {
      if (this.options.stateless) await session.reset();
      return session.generate(options);
    }, options.abortSignal);
  }
  complete(input = "", options) {
    return this.use(async (session) => {
      if (this.options.stateless) await session.reset();
      return session.complete(input, options);
    }, options?.abortSignal);
  }
  embed(input = "", options) {
    return this.use((session) => session.embed(input), options?.abortSignal);
  }
  reset() {
    return this.use((session) => session.reset());
  }
  async run(query = "", options = {}) {
    validateText(query, "query");
    const maxSteps = validateInteger(options.maxSteps ?? 8, "maxSteps", 1, 32);
    const strict = strictOption(options.strict);
    const completion = options.maxNewTokens === void 0 ? {} : { maxNewTokens: options.maxNewTokens };
    return this.use(async (session, signal) => {
      if (this.options.stateless) await session.reset();
      let response = await session.complete(query, completion);
      const executed = [];
      for (let step = 0; step < maxSteps; step++) {
        checkSuccess(response);
        if (response.type !== "call" || !response.function_calls.length) break;
        const results = [];
        for (const call of response.function_calls) {
          signal.throwIfAborted();
          const ungrounded = response.validation?.ungrounded?.some((path) => path === call.name || path.startsWith(`${call.name}.`));
          if (strict && (ungrounded || response.validation?.negation)) {
            results.push({ error: "The model flagged this call as ungrounded." });
            continue;
          }
          const tools = this.options.tools;
          const definition = tools && !Array.isArray(tools) && Object.hasOwn(tools, call.name) ? tools[call.name] : void 0;
          if (!definition?.execute) {
            results.push({ error: `No execute function registered for ${call.name}.` });
            continue;
          }
          try {
            await validateToolInput(definition, call.arguments);
            signal.throwIfAborted();
            const value = await definition.execute(call.arguments, { abortSignal: signal });
            results.push(JSON.parse(JSON.stringify(value ?? null, (_key, item) => typeof item === "bigint" ? String(item) : item)));
          } catch (error) {
            signal.throwIfAborted();
            results.push({ error: errorMessage(error) });
          }
        }
        executed.push(...results);
        signal.throwIfAborted();
        response = await session.complete(JSON.stringify(results), completion);
      }
      checkSuccess(response);
      return {
        ...response,
        results: executed
      };
    }, options.abortSignal);
  }
  async extract(text, schema, options = {}) {
    validateText(text, "text");
    const strict = strictOption(options.strict);
    const definition = tool({ inputSchema: schema });
    return this.use(async (session) => {
      await session.reset();
      const result = await session.complete(text, {
        tools: { extract: definition },
        ...options.maxNewTokens === void 0 ? {} : { maxNewTokens: options.maxNewTokens }
      });
      checkSuccess(result);
      if (strict && (result.validation?.ungrounded?.length || result.validation?.negation)) throw new ExtractionValidationError();
      const call = result.function_calls.find((call2) => call2.name === "extract");
      if (!call) return null;
      await validateToolInput(definition, call.arguments);
      return call.arguments;
    }, options.abortSignal);
  }
};

// node_modules/cactus-needle/dist/runtime/audio.js
var SPEECH_LANGUAGES = [
  "en",
  "de",
  "fr",
  "es",
  "it",
  "nl",
  "pl"
];
function invalid(message) {
  throw new NeedleError("INVALID_ARGUMENT", message);
}
function transcriptionSettings(options) {
  const { language, keywords, wordTimestamps } = options;
  if (language !== void 0 && !SPEECH_LANGUAGES.includes(language)) invalid(`language must be one of ${SPEECH_LANGUAGES.join(", ")}.`);
  if (wordTimestamps !== void 0 && typeof wordTimestamps !== "boolean") invalid("wordTimestamps must be a boolean.");
  if (keywords !== void 0) {
    if (!Array.isArray(keywords) || keywords.length > 100) invalid("keywords must be an array of at most 100 phrases.");
    for (const keyword of keywords) {
      validateText(keyword, "keyword");
      if (!keyword.trim() || keyword.length > 256 || /[\r\n]/.test(keyword)) invalid("Each keyword must be a nonempty phrase of at most 256 characters without newlines.");
    }
  }
  return {
    ...language === void 0 ? {} : { language },
    ...keywords === void 0 ? {} : { keywords: [...keywords] },
    ...wordTimestamps === void 0 ? {} : { wordTimestamps }
  };
}

// node_modules/cactus-needle/dist/speech-client.js
var SpeechClient = class extends Resident {
  read;
  #stream;
  constructor(load2, read) {
    super(load2);
    this.read = read;
  }
  async transcribe(audio, options = {}) {
    options.abortSignal?.throwIfAborted();
    this.#available();
    const settings = transcriptionSettings(options);
    return this.use(async (session, signal) => {
      const input = await this.read(audio, signal);
      signal.throwIfAborted();
      return session.transcribe(input, settings);
    }, options.abortSignal);
  }
  async embed(audio, options = {}) {
    options.abortSignal?.throwIfAborted();
    this.#available();
    return this.use(async (session, signal) => {
      const input = await this.read(audio, signal);
      signal.throwIfAborted();
      return session.embedAudio(input);
    }, options.abortSignal);
  }
  #available() {
    this.assertOpen();
    if (this.#stream) throw new NeedleError("INVALID_ARGUMENT", "Finish or close the active transcription stream first.");
  }
  async *stream(chunks, options = {}) {
    options.abortSignal?.throwIfAborted();
    this.#available();
    const settings = transcriptionSettings(options);
    const controller = new AbortController();
    this.#stream = controller;
    const signal = options.abortSignal ? AbortSignal.any([controller.signal, options.abortSignal]) : controller.signal;
    const abort = () => {
      this.close();
    };
    options.abortSignal?.addEventListener("abort", abort, { once: true });
    let rejectCancelled;
    const cancelled = new Promise((_resolve, reject) => {
      rejectCancelled = reject;
    });
    cancelled.catch(() => {
    });
    const onCancel = () => rejectCancelled(options.abortSignal?.aborted ? options.abortSignal.reason : signal.reason);
    signal.addEventListener("abort", onCancel, { once: true });
    let iterator;
    let started = false;
    let finished = false;
    try {
      iterator = Symbol.asyncIterator in chunks ? chunks[Symbol.asyncIterator]() : chunks[Symbol.iterator]();
      while (true) {
        signal.throwIfAborted();
        const next = await Promise.race([iterator.next(), cancelled]);
        if (next.done) break;
        started = true;
        yield await this.use((session) => session.streamTranscribe(next.value, settings), signal);
      }
      if (started) {
        const tail = await this.use((session) => session.streamTranscribe(void 0, settings), signal);
        finished = true;
        yield tail;
      }
    } finally {
      options.abortSignal?.removeEventListener("abort", abort);
      signal.removeEventListener("abort", onCancel);
      if (started && !finished && !signal.aborted) try {
        await this.use((session) => session.streamTranscribe(void 0, settings));
      } catch {
        await this.close();
      }
      this.#stream = void 0;
      if (iterator?.return) {
        const cleanup = Promise.resolve().then(() => iterator?.return?.());
        if (signal.aborted) cleanup.catch(() => {
        });
        else await cleanup;
      }
    }
  }
  close() {
    this.#stream?.abort(new NeedleError("CLOSED", "This transcription stream was closed."));
    return super.close();
  }
};

// node_modules/cactus-needle/dist/runtime/rpc-session.js
var RpcSession = class {
  transport;
  maxNewTokens;
  ready;
  #pending = /* @__PURE__ */ new Map();
  #rejectReady;
  #nextId = 0;
  #closed = false;
  #closing;
  constructor(transport, maxNewTokens) {
    this.transport = transport;
    this.maxNewTokens = maxNewTokens;
    this.ready = new Promise((resolveReady, rejectReady) => {
      this.#rejectReady = rejectReady;
      transport.listen((message) => {
        if (this.#closed) return;
        if (message.type === "ready") resolveReady();
        else if (message.type === "error" && message.id === void 0) this.#fail(new NeedleError(message.code, message.message));
        else if ("id" in message && message.id !== void 0) {
          const pending = this.#pending.get(message.id);
          this.#pending.delete(message.id);
          if (message.type === "error") pending?.reject(new NeedleError(message.code, message.message));
          else if (message.type === "result") pending?.resolve(message.value);
        }
        if (!this.#closed && this.#pending.size === 0) transport.unref?.();
      }, (cause) => {
        if (!this.#closed) this.#fail(new NeedleError("WORKER_ERROR", `Inference worker failed: ${cause.message}`, { cause }));
      });
    });
  }
  #fail(error) {
    this.#closed = true;
    this.#rejectReady(error);
    for (const pending of this.#pending.values()) pending.reject(error);
    this.#pending.clear();
    this.transport.ref?.();
    this.#closing ??= this.transport.terminate();
    return this.#closing;
  }
  async #request(command, signal) {
    signal?.throwIfAborted();
    if (this.#closed) throw new NeedleError("CLOSED", "This model session is closed.");
    const abort = () => {
      this.close();
    };
    signal?.addEventListener("abort", abort, { once: true });
    try {
      const result = await new Promise((resolveResult, reject) => {
        const id = this.#nextId++;
        this.#pending.set(id, {
          resolve: resolveResult,
          reject
        });
        this.transport.ref?.();
        try {
          this.transport.send({
            ...command,
            id
          });
        } catch (cause) {
          this.#fail(new NeedleError("WORKER_ERROR", errorMessage(cause), { cause }));
        }
      });
      signal?.throwIfAborted();
      return result;
    } catch (error) {
      if (signal?.aborted) throw signal.reason;
      throw error;
    } finally {
      signal?.removeEventListener("abort", abort);
    }
  }
  async generate({ prompt, tools, maxOutputTokens, abortSignal }) {
    abortSignal?.throwIfAborted();
    const raw = await this.complete(prompt, {
      ...tools === void 0 ? {} : { tools },
      ...maxOutputTokens === void 0 ? {} : { maxNewTokens: maxOutputTokens },
      ...abortSignal === void 0 ? {} : { abortSignal }
    });
    abortSignal?.throwIfAborted();
    if (!raw.success) throw new NeedleError("ENGINE_ERROR", raw.error ?? "Generation failed.");
    const convert = (calls) => calls.map((call) => ({
      toolName: call.name,
      input: call.arguments
    }));
    return {
      toolCalls: convert(raw.function_calls),
      suppressedToolCalls: convert(raw.suppressed_calls),
      confidence: raw.confidence,
      reasoning: raw.reasoning,
      raw
    };
  }
  async complete(input = "", options = {}) {
    options.abortSignal?.throwIfAborted();
    validateText(input, "input");
    const maxNewTokens = validateInteger(options.maxNewTokens ?? this.maxNewTokens, "maxNewTokens", 1, 65536);
    return await this.#request({
      method: "complete",
      input,
      maxNewTokens,
      ...options.tools === void 0 ? {} : { toolsJson: serializeTools(options.tools) }
    }, options.abortSignal);
  }
  async embed(input = "", options = {}) {
    options.abortSignal?.throwIfAborted();
    validateText(input, "input");
    return await this.#request({
      method: "embed",
      input
    }, options.abortSignal);
  }
  async transcribe(audio, { abortSignal, ...options } = {}) {
    abortSignal?.throwIfAborted();
    const settings = transcriptionSettings(options);
    return await this.#request({
      method: "transcribe",
      audio,
      settings
    }, abortSignal);
  }
  async embedAudio(audio) {
    return await this.#request({
      method: "embedAudio",
      audio
    });
  }
  async streamTranscribe(audio, settings) {
    return await this.#request({
      method: "streamTranscribe",
      audio,
      settings
    });
  }
  async reset() {
    await this.#request({ method: "reset" });
  }
  close() {
    return this.#closing ?? this.#fail(new NeedleError("CLOSED", "This Needle instance was closed."));
  }
  [Symbol.asyncDispose]() {
    return this.close();
  }
};

// node_modules/cactus-needle/dist/browser/audio.js
var readAudio = async (source, signal) => {
  signal.throwIfAborted();
  if (typeof source === "string" || source instanceof URL) {
    const response = await fetch(source, { signal });
    if (!response.ok) throw new NeedleError("DOWNLOAD_FAILED", `Audio download failed: HTTP ${response.status}.`);
    return new Uint8Array(await response.arrayBuffer());
  }
  if (source instanceof Blob) return new Uint8Array(await source.arrayBuffer());
  return source;
};

// node_modules/cactus-needle/dist/browser/session.js
function resolveUrl(value, label) {
  try {
    const url = new URL(value, globalThis.location?.href);
    if (!["http:", "https:"].includes(url.protocol)) throw new Error("Expected an HTTP(S) URL.");
    return url.href;
  } catch (cause) {
    throw new NeedleError("INVALID_ARGUMENT", `${label} must be an HTTP(S) URL or page-relative path.`, { cause });
  }
}
async function loadSession(options, modelKind) {
  options.abortSignal?.throwIfAborted();
  const artifact = modelKind === "needle3" ? DEFAULT_MODEL : DEFAULT_SPEECH_MODEL;
  const shared = configuration(options);
  const tokens = validateInteger(options.maxOutputTokens ?? options.maxNewTokens ?? 512, "maxOutputTokens", 1, 65536);
  for (const key of ["cache", "offline"]) if (options[key] !== void 0 && typeof options[key] !== "boolean") throw new NeedleError("INVALID_ARGUMENT", `${key} must be a boolean.`);
  if (options.modelSha256 !== void 0 && !/^[a-f0-9]{64}$/i.test(options.modelSha256)) throw new NeedleError("INVALID_ARGUMENT", "modelSha256 must be a 64-character hex SHA-256 digest.");
  if (options.onDownloadProgress !== void 0 && typeof options.onDownloadProgress !== "function") throw new NeedleError("INVALID_ARGUMENT", "onDownloadProgress must be a function.");
  const input = options.model ?? artifact.url;
  const model2 = typeof input === "string" || input instanceof URL ? resolveUrl(input, "model") : input instanceof ArrayBuffer ? new Uint8Array(input.slice(0)) : input instanceof Uint8Array ? new Uint8Array(input) : void 0;
  if (model2 === void 0) throw new NeedleError("INVALID_ARGUMENT", "model must be a URL, ArrayBuffer, or Uint8Array.");
  const pinned = model2 === artifact.url;
  if (pinned && options.modelSha256 !== void 0 && options.modelSha256.toLowerCase() !== artifact.sha256) throw new NeedleError("INVALID_ARGUMENT", "The default model checksum cannot be overridden.");
  const config = {
    ...shared,
    modelKind,
    model: model2,
    wasmUrl: options.wasmUrl === void 0 ? new URL("../../vendor/needle.wasm", import.meta.url).href : resolveUrl(options.wasmUrl, "wasmUrl"),
    cache: options.cache ?? true,
    offline: options.offline ?? false,
    ...pinned ? {
      modelSha256: artifact.sha256,
      modelSize: artifact.size
    } : options.modelSha256 ? { modelSha256: options.modelSha256.toLowerCase() } : {}
  };
  if (typeof Worker === "undefined" || typeof WebAssembly === "undefined") throw new NeedleError("UNSUPPORTED_ENVIRONMENT", "Use the browser entry in a browser with WebAssembly and module workers. For Node.js, import cactus-needle.");
  if (!globalThis.crypto?.subtle) throw new NeedleError("UNSUPPORTED_ENVIRONMENT", "Browser inference requires HTTPS or localhost for integrity verification.");
  let worker;
  try {
    worker = options.workerUrl === void 0 ? new Worker(new URL("./worker.js", import.meta.url), {
      type: "module",
      name: "cactus-needle"
    }) : new Worker(resolveUrl(options.workerUrl, "workerUrl"), {
      type: "module",
      name: "cactus-needle"
    });
  } catch (cause) {
    throw new NeedleError("WORKER_ERROR", "Cannot start the inference worker. Check workerUrl and your worker-src Content Security Policy.", { cause });
  }
  const session = new RpcSession({
    send: (request) => worker.postMessage(request),
    terminate: async () => {
      worker.terminate();
    },
    listen(onMessage, onError) {
      worker.onmessage = ({ data }) => {
        if (data.type === "progress") try {
          options.onDownloadProgress?.(data.progress);
        } catch (error) {
          onError(error instanceof Error ? error : new Error(String(error)));
        }
        else onMessage(data);
      };
      worker.onerror = (event) => {
        event.preventDefault();
        onError(new Error(event.message || "Could not load worker."));
      };
      worker.onmessageerror = () => onError(/* @__PURE__ */ new Error("Could not decode a worker message."));
    }
  }, tokens);
  const abort = () => {
    session.close();
  };
  options.abortSignal?.addEventListener("abort", abort, { once: true });
  try {
    worker.postMessage({
      type: "init",
      config
    }, model2 instanceof Uint8Array ? [model2.buffer] : []);
    await session.ready;
    options.abortSignal?.throwIfAborted();
    return session;
  } catch (error) {
    await session.close();
    if (options.abortSignal?.aborted) throw options.abortSignal.reason;
    throw error;
  } finally {
    options.abortSignal?.removeEventListener("abort", abort);
  }
}

// node_modules/cactus-needle/dist/shortcuts.js
var DefaultModel = class {
  create;
  #model;
  constructor(create) {
    this.create = create;
  }
  #acquire(options, signal) {
    signal?.throwIfAborted();
    const custom = Object.values(options).some((value) => value !== void 0);
    const model2 = custom ? this.create(options) : this.#model ?? this.create();
    if (!custom) this.#model = model2;
    return {
      model: model2,
      release: async (error) => {
        const closed = signal?.aborted || error instanceof NeedleError && (error.code === "CLOSED" || error.code === "WORKER_ERROR");
        if (custom) await model2.close();
        else if (closed && this.#model === model2) {
          this.#model = void 0;
          await model2.close();
        }
      }
    };
  }
  async use(options, signal, run) {
    const { model: model2, release } = this.#acquire(options, signal);
    let failure;
    try {
      return await run(model2);
    } catch (error) {
      failure = error;
      throw error;
    } finally {
      await release(failure);
    }
  }
  async *stream(options, signal, run) {
    const { model: model2, release } = this.#acquire(options, signal);
    let failure;
    try {
      yield* run(model2);
    } catch (error) {
      failure = error;
      throw error;
    } finally {
      await release(failure);
    }
  }
  async close() {
    const model2 = this.#model;
    this.#model = void 0;
    await model2?.close();
  }
};
function shortcuts(textModel, speechModel2) {
  const text = new DefaultModel(textModel);
  const speech = new DefaultModel(speechModel2);
  return {
    stream(chunks, options) {
      const { language, keywords, abortSignal, ...loading } = options ?? {};
      return speech.stream(loading, abortSignal, (model2) => model2.stream(chunks, {
        ...language === void 0 ? {} : { language },
        ...keywords === void 0 ? {} : { keywords },
        ...abortSignal === void 0 ? {} : { abortSignal }
      }));
    },
    async transcribe(audio, options) {
      const { language, keywords, wordTimestamps, abortSignal, ...loading } = options ?? {};
      return speech.use(loading, abortSignal, (model2) => model2.transcribe(audio, {
        ...language === void 0 ? {} : { language },
        ...keywords === void 0 ? {} : { keywords },
        ...wordTimestamps === void 0 ? {} : { wordTimestamps },
        ...abortSignal === void 0 ? {} : { abortSignal }
      }));
    },
    async extract(input, schema, options) {
      const { strict, maxNewTokens, abortSignal, ...loading } = options ?? {};
      return text.use(loading, abortSignal, (model2) => model2.extract(input, schema, {
        ...strict === void 0 ? {} : { strict },
        ...maxNewTokens === void 0 ? {} : { maxNewTokens },
        ...abortSignal === void 0 ? {} : { abortSignal }
      }));
    },
    async close() {
      await Promise.all([text.close(), speech.close()]);
    }
  };
}

// node_modules/cactus-needle/dist/browser/api.js
function load(options, modelKind, signal) {
  if (options.weights !== void 0 && options.model !== void 0) throw new NeedleError("INVALID_ARGUMENT", "Supply weights or model, not both.");
  return loadSession({
    ...options,
    stateless: false,
    abortSignal: options.abortSignal ? AbortSignal.any([signal, options.abortSignal]) : signal,
    ...options.weights === void 0 ? {} : { model: options.weights }
  }, modelKind);
}
var Needle = class extends Agent {
  constructor(options = {}) {
    super((signal) => load(options, "needle3", signal), options);
  }
};
var Whistle = class extends SpeechClient {
  constructor(options = {}) {
    super((signal) => load(options, "whistle", signal), readAudio);
  }
};
var { transcribe, stream, extract, close } = shortcuts((options) => new Needle(options), (options) => new Whistle(options));

// evokb-whistle-page.js
// One independent filter per utterance. Never trim speech or send padding to Whistle.
async function cleanPcm(raw) {
  try {
    const response = await fetch('/voice/cleanup.wasm');
    if (!response.ok) return raw;
    const { instance } = await WebAssembly.instantiate(await response.arrayBuffer());
    const dsp = instance.exports;
    const frame = new Int16Array(dsp.memory.buffer, dsp.frame_address(), 320);
    const output = new Int16Array(raw.length);
    for (let offset = 0; offset < raw.length; offset += frame.length) {
      const part = raw.subarray(offset, offset + frame.length);
      if (part.length < frame.length) frame.fill(0);
      frame.set(part);
      dsp.clean_frame();
      output.set(frame.subarray(0, part.length), offset);
    }
    return output;
  } catch { return raw; }
}

// SPDX-License-Identifier: Apache-2.0
// 20 ms windows, three Goertzel probes per perceptual band. Mean removal
// and unit length make distance independent of microphone gain.
function fingerprint(pcm) {
  const edges = [100,250,400,550,700,850,1050,1250,1450,1700,2000,2350,2750,3200,3850,4800,6400];
  const coeff = Array.from({length:48},(_,i)=>{
    const j = Math.floor(i/3);
    return 2*Math.cos(Math.PI*(edges[j]+(edges[j+1]-edges[j])*(i%3+0.5)/3)/8000);
  });
  const window = Float64Array.from({length:320},(_,i)=>0.5-0.5*Math.cos(2*Math.PI*i/319));
  const work = new Float64Array(320), levels = [];
  for(let t=0;t+320<=pcm.length;t+=320){
    let energy=0;
    for(let i=t;i<t+320;i++) energy+=pcm[i]*pcm[i];
    levels.push(energy/320);
  }
  const gate = Math.max(90**2,Math.max(...levels)*0.004);
  const start = levels.findIndex(x=>x>=gate);
  let end = levels.length-1;
  while(end>=0 && levels[end]<gate) end--;
  if(start<0 || end-start<5 || levels.filter(x=>x>=gate).length<6) return null;
  const frames=[];
  for(let t=start;t<=end;t++){
    if(levels[t]<gate/4){ frames.push(...Array(16).fill(0)); continue; }
    for(let i=0;i<320;i++) work[i]=pcm[t*320+i]*window[i];
    const bands=Array(16).fill(0);
    for(let j=0;j<48;j++){
      let a=0,b=0;
      const c=coeff[j];
      for(let i=0;i<320;i++){ const y=work[i]+c*a-b; b=a; a=y; }
      bands[Math.floor(j/3)]+=Math.max(0,a*a+b*b-c*a*b);
    }
    const floor=Math.max(...bands)*0.0001+1;
    const logs=bands.map(x=>Math.log(x+floor));
    const avg=logs.reduce((a,b)=>a+b)/16;
    const centered=logs.map(x=>x-avg);
    const scale=120/Math.max(0.01,Math.hypot(...centered));
    frames.push(...centered.map(x=>Math.round(x*scale)));
  }
  return frames;
}

async function matchVoice(pcm,refs){
  if(!refs?.length) return null;
  const live=fingerprint(pcm);
  if(!live) return null;
  const response=await fetch('/voice/cleanup.wasm');
  const dsp=(await WebAssembly.instantiate(await response.arrayBuffer())).instance.exports;
  new Int8Array(dsp.memory.buffer,dsp.live_address(),24000).set(live);
  const buffer=new Int8Array(dsp.memory.buffer,dsp.example_address(),4800);
  const scores=new Map();
  for(const [label,frames] of refs.slice(0,24)){
    if(!frames?.length || frames.length>4800 || frames.length%16) continue;
    buffer.set(frames);
    const distance=dsp.voice_distance(live.length/16,frames.length/16);
    scores.set(label,Math.min(scores.get(label)??2,distance));
  }
  return chooseMatch(scores);
}

function chooseMatch(scores){
  const ranked=[...scores].sort((a,b)=>a[1]-b[1]);
  // A phrase and its own constituent words are not competing transcriptions.
  for(const [phrase,score] of ranked){
    if(score>0.14) break;
    if(!phrase.includes(' ')) continue;
    const words=new Set(phrase.split(' '));
    const support=[...words].filter(w=>w.length>=3 && (scores.get(w)??2)<=0.14);
    if(support.length<2) continue;
    const conflict=ranked.some(([label,d])=>label!==phrase && !words.has(label) && d-score<0.045);
    if(!conflict) return phrase;
  }
  const [best,next]=ranked;
  if(!best || best[1]>0.14 || (next && next[1]-best[1]<0.045)) return null;
  return best[0];
}

async function buildProfile(){
  try {
    const decoder=new OfflineAudioContext(1,16000,16000);
    const labels=await (await fetch('/training/index')).json();
    const refs=[];
    for(let i=0;i<labels.length;i++){
      try {
        const response=await fetch('/training/'+i);
        if(!response.ok) continue;
        const audio=await decoder.decodeAudioData(await response.arrayBuffer());
        if(audio.duration>8 || audio.sampleRate!==16000) continue;
        const raw=Int16Array.from(audio.getChannelData(0),x=>Math.max(-32768,Math.min(32767,x*32768)));
        const frames=fingerprint(await cleanPcm(raw));
        if(frames && frames.length<=4800) refs.push([labels[i],frames]);
      } catch { /* Skip unreadable samples without losing the rest. */ }
    }
    EvoTrainer.finish(JSON.stringify(refs));
  } catch { EvoTrainer.finish('[]'); }
}
if(window.EvoTrainer) buildProfile();
async function trainerHints(token) {
  try {
    const response = await fetch('/hints/' + token);
    return response.ok ? await response.json() : [];
  } catch { return []; }
}

window.transcribe = async token => {
  let recognizer;
  try {
    const response = await fetch('/audio/' + token);
    if (!response.ok) throw Error('Recording unavailable');
    const [pcm, profile] = await Promise.all([
      cleanPcm(new Int16Array(await response.arrayBuffer())), trainerHints(token)
    ]);
    const hints = Array.isArray(profile) ? profile : profile.hints;
    const match = await matchVoice(pcm,profile.refs).catch(()=>null);
    const keywords = match ? [...new Set([match,...hints])] : hints;
    const samples = Float32Array.from(pcm, value => value / 32768);
    recognizer = new Whistle({model:'/voice/models/whistle.cact', modelSha256:'b6e02f048568ac5d01a2042556c658061e699acbc0aa2a1439f52f3d461dffeb', wasmUrl:'/voice/whistle/needle.wasm', workerUrl:'/voice/inference.js', cache:false});
    const plain = () => recognizer.transcribe(samples, {language:'en'});
    const result = keywords.length
      ? await recognizer.transcribe(samples, {language:'en', keywords}).catch(plain)
      : await plain();
    EvoSpeech.result(token, result.text || '');
  } catch (error) {
    const msg = String(error);
    const codes = ['UNSUPPORTED_ENVIRONMENT', 'INVALID_ARGUMENT', 'WORKER_ERROR', 'MODEL_ERROR', 'INFERENCE_ERROR', 'NETWORK_ERROR'];
    const code = msg.includes('Recording unavailable') ? 'recording-unavailable' : msg.includes('Failed to fetch') ? 'fetch-failed' : codes.includes(error?.code) ? error.code : 'OTHER';
    EvoSpeech.failure(token, code);
  } finally {
    await recognizer?.close().catch(() => {});
  }
};