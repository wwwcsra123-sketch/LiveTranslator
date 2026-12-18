"use client";
import { useEffect, useRef, useState } from "react";
import {
  AudioLines,
  BookOpen,
  Activity,
  Download,
  ArrowRight,
  RotateCcw,
  Maximize,
  Minimize,
  Volume2,
  VolumeX,
  Play,
  Pause,
  Copy,
  Check,
  Plus,
  Trash2,
  Pencil,
  SlidersHorizontal,
  MonitorPlay,
  FileText,
  Smartphone,
  X,
  CircleHelp,
  ChevronRight,
  Languages,
  FileDown,
  Info,
  Square,
} from "lucide-react";

const sample = [
  [
    "今日の夕焼けは本当にきれいだね。",
    "El atardecer de hoy es precioso, ¿verdad?",
  ],
  ["ここから東京タワーが見えるよ。", "Desde aquí se ve la Torre de Tokio."],
  [
    "もうすぐ街の明かりがつくね。",
    "Pronto se encenderán las luces de la ciudad.",
  ],
  ["もう少しここにいようか。", "¿Nos quedamos un rato más?"],
  ["明日も晴れるといいね。", "Ojalá mañana también haga sol."],
  ["そろそろ帰ろうか。", "¿Ya nos vamos a casa?"],
];
const colors = ["#ffffff", "#ffe16a", "#68edce", "#79baff", "#efa1d7"];
const defaults = {
  size: 22,
  color: colors[0],
  position: 2,
  opacity: 65,
  original: true,
};
const clock = (t: number) => `00:${String(Math.floor(t)).padStart(2, "0")}`;
const allText = sample
  .map(([ja, es], i) => `${clock(i * 5)}  ${ja}\n${es}`)
  .join("\n\n");
function save(name: string, text: string, type = "text/plain") {
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([text], { type }));
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
}
const tabs = ["Traductor", "Glosario", "Diagnóstico"];
const fieldNames = [
  "Expresión japonesa",
  "Traducción preferida",
  "Lectura",
  "Alias",
  "Contexto japonés",
];
function Range({
  label,
  value,
  set,
  min = 0,
  max = 100,
}: {
  label: string;
  value: number;
  set: (n: number) => void;
  min?: number;
  max?: number;
}) {
  return (
    <input
      aria-label={label}
      type="range"
      value={value}
      min={min}
      max={max}
      onChange={(e) => set(+e.target.value)}
      style={{
        background: `linear-gradient(to right,var(--accent) ${((value - min) * 100) / (max - min)}%,var(--track) 0)`,
      }}
    />
  );
}
export default function Page() {
  const [tab, setTab] = useState(0),
    [settings, update] = useState(defaults),
    [terms, setTerms] = useState<string[][]>([]),
    [modal, show] = useState(""),
    [edit, editing] = useState(-1),
    [ready, loaded] = useState(false),
    [toast, msg] = useState("");
  const [time, seek] = useState(0),
    [playing, play] = useState(false),
    [muted, mute] = useState(false),
    [full, expand] = useState(false);
  const [release, setRelease] = useState<{
    version: string;
    bytes: number;
    sha256: string;
  }>();
  const audio = useRef<HTMLAudioElement>(null),
    frame = useRef<HTMLDivElement>(null),
    list = useRef<HTMLDivElement>(null),
    dialog = useRef<HTMLDialogElement>(null);
  const index = Math.min(5, Math.floor(time / 5));
  const patch = (p: Partial<typeof defaults>) =>
    update((s) => ({ ...s, ...p }));
  useEffect(() => {
    try {
      const data = JSON.parse(localStorage.ltprofile);
      if (data?.liveTranslate === 1) {
        update(data.settings);
        setTerms(data.terms);
      }
    } catch {}
    loaded(true);
    fetch("/api/release")
      .then((r) => r.json())
      .then(setRelease)
      .catch(() => {});
    const change = () => expand(!!document.fullscreenElement);
    document.addEventListener("fullscreenchange", change);
    return () => document.removeEventListener("fullscreenchange", change);
  }, []);
  useEffect(() => {
    if (ready)
      try {
        localStorage.ltprofile = JSON.stringify({
          liveTranslate: 1,
          settings,
          terms,
        });
      } catch {}
  }, [settings, terms, ready]);
  useEffect(() => {
    if (modal) dialog.current?.showModal();
    else dialog.current?.close();
  }, [modal]);
  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => msg(""), 3200);
    return () => clearTimeout(t);
  }, [toast]);
  useEffect(() => {
    const box = list.current;
    if (box) {
      const row = box.children[index] as HTMLElement;
      box.scrollTo({
        top: Math.max(0, row.offsetTop - 65),
        behavior: "smooth",
      });
    }
  }, [index, tab]);
  function jump(n: number) {
    if (audio.current) {
      audio.current.currentTime = n;
      seek(n);
    }
  }
  function toggle() {
    const a = audio.current;
    if (a) {
      if (a.paused) {
        if (time >= 30) jump(0);
        a.play().catch(() => msg("No se pudo reproducir la muestra"));
      } else a.pause();
    }
  }
  async function fullscreen() {
    try {
      if (document.fullscreenElement) await document.exitFullscreen();
      else if (full) expand(false);
      else await frame.current!.requestFullscreen();
    } catch {
      expand(!full);
    }
  }
  async function copy(text: string) {
    try {
      await navigator.clipboard.writeText(text);
      msg("Copiado al portapapeles");
    } catch {
      show("texto");
    }
  }
  function exportProfile() {
    save(
      "LiveTranslate.json",
      JSON.stringify({ liveTranslate: 1, ...settings, terms }),
      "application/json",
    );
    show("perfil");
  }
  const exportBtn = (
    <button className="wide export" onClick={exportProfile}>
      <FileDown size={18} />
      Exportar perfil
    </button>
  );
  const download = (
    <a className="primary" href="/LiveTranslate.apk" download>
      <Download size={18} />
      Descargar APK
    </a>
  );
  return (
    <>
      <header>
        <div className="container bar">
          <button className="brand" onClick={() => setTab(0)}>
            <span>
              <AudioLines size={25} strokeWidth={2.7} />
            </span>
            LiveTranslate
          </button>
          <nav>
            {[MonitorPlay, BookOpen, Activity].map((Icon, i) => (
              <button
                key={i}
                className={tab === i ? "selected" : ""}
                onClick={() => {
                  if (i !== tab) {
                    audio.current?.pause();
                    seek(0);
                    setTab(i);
                  }
                }}
              >
                <Icon size={18} />
                {tabs[i]}
              </button>
            ))}
          </nav>
          <div className="actions">
            <button
              className="icon help"
              title="Guía de instalación"
              onClick={() => show("instalar")}
            >
              <CircleHelp size={21} />
            </button>
            <button className="primary" onClick={() => show("instalar")}>
              <Download size={18} />
              Descargar APK
            </button>
          </div>
        </div>
      </header>
      <main className="container">
        {tab === 0 ? (
          <>
            <div className="topline">
              <h1>
                <span className="flag japan" />
                Japonés <ArrowRight size={22} />
                <span className="flag spain" />
                Español
              </h1>
              <button className="guide" onClick={() => show("instalar")}>
                <Smartphone size={17} />
                Guía de instalación
                <ChevronRight size={15} />
              </button>
            </div>
            <div className="dashboard">
              <div className="left">
                <div className={"player " + (full ? "full" : "")} ref={frame}>
                  <audio
                    ref={audio}
                    src="/atardecer.mp3"
                    muted={muted}
                    onTimeUpdate={(e) => seek(e.currentTarget.currentTime)}
                    onPlay={() => play(true)}
                    onPause={() => play(false)}
                    onEnded={() => {
                      jump(0);
                      play(false);
                    }}
                  />
                  <div className="scene" onClick={toggle} />
                  <div className="videoTop">
                    <button className="badge" onClick={() => show("muestra")}>
                      <i />
                      Vista previa
                    </button>
                    <button
                      className="glass"
                      title={
                        full
                          ? "Salir de pantalla completa"
                          : "Pantalla completa"
                      }
                      onClick={fullscreen}
                    >
                      {full ? <Minimize /> : <Maximize />}
                    </button>
                  </div>
                  <div
                    onClick={toggle}
                    className={"caption pos" + settings.position}
                    style={{
                      fontSize: `clamp(14px, ${settings.size / 7.7}cqw, ${settings.size * 1.75}px)`,
                      color: settings.color,
                    }}
                  >
                    <div
                      style={{
                        backgroundColor: `rgb(4 5 10 / ${settings.opacity}%)`,
                      }}
                    >
                      {settings.original && (
                        <small lang="ja">{sample[index][0]}</small>
                      )}
                      <div>{sample[index][1]}</div>
                    </div>
                  </div>
                  <div className="controls">
                    <button
                      title={playing ? "Pausar" : "Reproducir muestra"}
                      onClick={toggle}
                    >
                      {playing ? (
                        <Pause fill="currentColor" />
                      ) : (
                        <Play fill="currentColor" />
                      )}
                    </button>
                    <button
                      title={muted ? "Activar sonido" : "Silenciar"}
                      onClick={() => mute(!muted)}
                    >
                      {muted ? <VolumeX /> : <Volume2 />}
                    </button>
                    <time>
                      {clock(time)} <span>/</span> 00:30
                    </time>
                    <input
                      type="range"
                      aria-label="Tiempo"
                      min="0"
                      max="30"
                      step="0.01"
                      value={time}
                      onChange={(e) => jump(+e.target.value)}
                      style={{
                        background: `linear-gradient(to right,var(--accent) ${(time / 30) * 100}%,#ffffff50 0)`,
                      }}
                    />
                    <button
                      title="Acerca de la muestra"
                      onClick={() => show("muestra")}
                    >
                      <Info />
                    </button>
                  </div>
                </div>
                <section className="transcript">
                  <div className="sectionHead">
                    <h2>
                      <FileText />
                      Transcripción
                    </h2>
                    <div className="buttons">
                      <button
                        title="Copiar transcripción"
                        onClick={() => copy(allText)}
                      >
                        <Copy />
                      </button>
                      <button
                        title="Descargar subtítulos SRT"
                        onClick={() =>
                          save(
                            "Atardecer.srt",
                            sample
                              .map(
                                ([jp, es], i) =>
                                  `${i + 1}\n00:${clock(i * 5)},000 --> 00:${clock((i + 1) * 5)},000\n${settings.original ? jp + "\n" : ""}${es}\n`,
                              )
                              .join("\n"),
                          )
                        }
                      >
                        <Download />
                      </button>
                    </div>
                  </div>
                  <div className="lines" ref={list}>
                    {sample.map(([jp, es], i) => (
                      <button
                        key={i}
                        onClick={() => jump(i * 5)}
                        className={index === i ? "line current" : "line"}
                      >
                        <time>{clock(i * 5)}</time>
                        <span>
                          <small lang="ja">{jp}</small>
                          {es}
                        </span>
                        {i === index && <AudioLines size={19} />}
                      </button>
                    ))}
                  </div>
                </section>
              </div>
              <section className="settings">
                <div className="sectionHead">
                  <h2>
                    <SlidersHorizontal />
                    Subtítulos
                  </h2>
                  <button
                    className="icon"
                    title="Restablecer ajustes"
                    onClick={() => {
                      update(defaults);
                      msg("Estilo restablecido");
                    }}
                  >
                    <RotateCcw size={18} />
                  </button>
                </div>
                <div className="fields">
                  <div>
                    <div className="label">
                      Tamaño del texto<output>{settings.size} px</output>
                    </div>
                    <Range
                      label="Tamaño del texto"
                      min={14}
                      max={38}
                      value={settings.size}
                      set={(size) => patch({ size })}
                    />
                  </div>
                  <div>
                    <div className="label">Color del texto</div>
                    <div className="swatches">
                      {colors.map((c) => (
                        <button
                          key={c}
                          aria-label={"Color " + c}
                          style={{ background: c }}
                          className={settings.color === c ? "chosen" : ""}
                          onClick={() => patch({ color: c })}
                        >
                          {settings.color === c && (
                            <Check size={17} strokeWidth={3} />
                          )}
                        </button>
                      ))}
                      <label
                        className={
                          "rainbow " +
                          (!colors.includes(settings.color) ? "chosen" : "")
                        }
                        title="Color personalizado"
                      >
                        <Plus size={17} />
                        <input
                          type="color"
                          aria-label="Color personalizado"
                          value={settings.color}
                          onChange={(e) => patch({ color: e.target.value })}
                        />
                      </label>
                    </div>
                  </div>
                  <div>
                    <div className="label">
                      Opacidad del fondo<output>{settings.opacity}%</output>
                    </div>
                    <Range
                      label="Opacidad del fondo"
                      value={settings.opacity}
                      set={(opacity) => patch({ opacity })}
                    />
                  </div>
                  <div>
                    <div className="label">Posición</div>
                    <div className="positions">
                      {["Arriba", "Centro", "Abajo"].map((s, i) => (
                        <button
                          className={settings.position === i ? "chosen" : ""}
                          key={i}
                          onClick={() => patch({ position: i })}
                        >
                          <span>
                            <Square size={20} />
                            <b style={{ top: 5 + i * 4 }} />
                          </span>
                          {s}
                        </button>
                      ))}
                    </div>
                  </div>
                  <button
                    role="switch"
                    aria-checked={settings.original}
                    className="toggle"
                    onClick={() => patch({ original: !settings.original })}
                  >
                    Mostrar japonés
                    <span />
                  </button>
                  <div className="bottom">
                    {exportBtn}
                    <p>Importa el perfil en la app de Android.</p>
                  </div>
                </div>
              </section>
            </div>
          </>
        ) : tab === 1 ? (
          <>
            <div className="topline">
              <h1>
                <BookOpen />
                Glosario personal
              </h1>
              <button
                className="primary"
                onClick={() => {
                  editing(-1);
                  show("term");
                }}
              >
                <Plus size={17} />
                Añadir término
              </button>
            </div>
            <section className="details">
              <p>
                Define traducciones preferidas para nombres y expresiones. Los
                términos se guardan en este navegador y se incluyen en tu
                perfil.
              </p>
              {!terms.length && (
                <div className="empty">
                  <Languages size={36} />
                  <h2>Sin términos guardados</h2>
                  <button
                    onClick={() => {
                      editing(-1);
                      show("term");
                    }}
                  >
                    Añadir el primero
                  </button>
                </div>
              )}
              {terms.map((t, i) => (
                <div key={i} className="term">
                  <b>{t[0]}</b>
                  <ArrowRight size={18} />
                  <span>{t[1]}</span>
                  <button
                    title="Editar"
                    onClick={() => {
                      editing(i);
                      show("term");
                    }}
                  >
                    <Pencil size={17} />
                  </button>
                  <button
                    title="Eliminar"
                    onClick={() => {
                      editing(i);
                      show("borrar");
                    }}
                  >
                    <Trash2 size={17} />
                  </button>
                </div>
              ))}
              {exportBtn}
            </section>
          </>
        ) : (
          <>
            <div className="topline">
              <h1>
                <Activity />
                Diagnóstico
              </h1>
            </div>
            <section className="details">
              <h2>LiveTranslate Android · v1.0.0</h2>
              <p>
                APK de depuración firmada · Android 10 a 16 · ARM64 ·{" "}
                {release
                  ? (release.bytes / 1048576).toFixed(1) + " MiB"
                  : "Tamaño no disponible"}
              </p>
              <p>SHA-256</p>
              <code>{release?.sha256 || "No disponible"}</code>
              <h2>Procesamiento local</h2>
              <p>
                AudioPlaybackCapture · PCM mono a 16 kHz · bloques de 20 ms.
                Silero VAD detecta voz y ReazonSpeech INT8 reconoce japonés en
                ventanas progresivas. Google ML Kit traduce mediante inglés, lo
                que puede alterar el sentido.
              </p>
              <h2>Pruebas de reconocimiento</h2>
              <p>
                En cinco clips de referencia de sherpa-onnx (50,51 s de audio),
                la decodificación de ReazonSpeech INT8 tomó 1,53 s en total en
                la CPU del servidor, con dos hilos. No incluye carga, captura ni
                traducción. No es una medida de latencia en Android.
              </p>
              <p>
                La app muestra memoria, estado térmico, cola, pérdidas y
                percentiles de latencia durante la sesión. Este sitio no recibe
                telemetría del teléfono.
              </p>
              {download}
            </section>
          </>
        )}
      </main>
      <dialog
        ref={dialog}
        onCancel={() => show("")}
        onClick={(e) => {
          if (e.target === dialog.current) show("");
        }}
      >
        <div className="dialogBody">
          <button
            className="close icon"
            title="Cerrar"
            onClick={() => show("")}
          >
            <X size={20} />
          </button>
          {modal === "instalar" ? (
            <>
              <h2>
                <Smartphone />
                LiveTranslate Android
              </h2>
              <p>Versión 1.0.0 · Pruebas · ARM64 · Android 10 o superior</p>
              <ol>
                <li>
                  Descarga la APK firmada en tu teléfono. Ábrela y autoriza la
                  instalación desde tu navegador si Android lo solicita.
                </li>
                <li>
                  Con Wi-Fi, pulsa «Preparar modelos». Se descargarán unos 230
                  MB. Puedes importar tu perfil JSON antes de iniciar.
                </li>
                <li>
                  Selecciona una fuente. Activa la ventana flotante si quieres
                  ver subtítulos sobre otras apps.
                </li>
                <li>
                  Pulsa «Iniciar traducción» y autoriza el audio y la
                  proyección. No se usa el micrófono ni se graban imágenes.
                </li>
              </ol>
              <p>
                Solo se admite reproducción permitida. La traducción se ejecuta
                en Android, no en esta web.
              </p>
              {download}
            </>
          ) : modal === "term" ? (
            <form
              key={edit}
              onSubmit={(e) => {
                e.preventDefault();
                const data = new FormData(e.currentTarget);
                const row = fieldNames.map((k) => String(data.get(k)).trim());
                if (!row[0] || !row[1]) return;
                if (edit < 0 && terms.length >= 300) {
                  alert("Máximo de 300 términos");
                  return;
                }
                setTerms(
                  edit < 0
                    ? [...terms, row]
                    : terms.map((t, i) => (i === edit ? row : t)),
                );
                show("");
              }}
            >
              <h2>{edit < 0 ? "Añadir término" : "Editar término"}</h2>
              {fieldNames.map((n, i) => (
                <label key={n}>
                  {n}
                  {i > 1 ? " (opcional)" : ""}
                  <input
                    name={n}
                    required={i < 2}
                    maxLength={120}
                    defaultValue={terms[edit]?.[i]}
                  />
                </label>
              ))}
              <button className="primary">Guardar término</button>
            </form>
          ) : modal === "borrar" ? (
            <>
              <h2>¿Eliminar «{terms[edit]?.[0]}»?</h2>
              <button
                className="primary"
                onClick={() => {
                  setTerms(terms.filter((_, i) => i !== edit));
                  show("");
                }}
              >
                Eliminar término
              </button>
            </>
          ) : modal === "perfil" ? (
            <>
              <h2>
                <Check />
                Perfil exportado
              </h2>
              <p>
                Transfiere LiveTranslate.json al teléfono. En la app, detén la
                sesión y selecciona «Importar perfil de LiveTranslate». El
                archivo reemplaza el estilo y el glosario de Android.
              </p>
            </>
          ) : modal === "texto" ? (
            <textarea readOnly value={allText} />
          ) : (
            <>
              <h2>Audio de ejemplo</h2>
              <p>
                La vista previa usa una grabación sintética y traducciones de
                referencia para probar el estilo. No representa una sesión real
                del motor Android.
              </p>
              <p>
                Voz Mei · MMDAgent Project Team · Open JTalk ·{" "}
                <a href="/mei-license.txt" target="_blank">
                  CC BY 3.0
                </a>
              </p>
            </>
          )}
        </div>
      </dialog>
      {toast && <aside role="status">{toast}</aside>}
    </>
  );
}
