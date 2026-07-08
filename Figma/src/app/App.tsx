import { useState } from "react";
import {
  LayoutDashboard,
  MapPin,
  CalendarDays,
  ClipboardList,
  Shield,
  BarChart2,
  LogOut,
  ChevronLeft,
  ChevronRight,
  AlertTriangle,
  Clock,
  UserX,
  FileSpreadsheet,
  FileText,
  Edit2,
  X,
  ChevronDown,
  Bell,
  Settings,
  Lock,
  User,
  Building2,
  CheckCircle2,
  AlertCircle,
  XCircle,
  Download,
  Search,
  Plus,
  RefreshCw,
  ArrowLeft,
} from "lucide-react";
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from "recharts";

type Screen =
  | "login"
  | "error403"
  | "dashboard"
  | "master-data"
  | "shifts"
  | "attendance"
  | "audit"
  | "reports";

// ─── Static data ──────────────────────────────────────────────────────────────

const weeklyChartData = [
  { day: "Mon", punctual: 42, tardy: 8, absent: 2 },
  { day: "Tue", punctual: 38, tardy: 12, absent: 3 },
  { day: "Wed", punctual: 45, tardy: 6, absent: 1 },
  { day: "Thu", punctual: 40, tardy: 9, absent: 4 },
  { day: "Fri", punctual: 35, tardy: 11, absent: 5 },
  { day: "Sat", punctual: 28, tardy: 7, absent: 2 },
  { day: "Sun", punctual: 22, tardy: 4, absent: 1 },
];

const attendanceRows = [
  { id: 1, name: "Marcus Johnson", date: "2026-07-01", shift: "Mañana 06:00–14:00",  timestamp: "06:03:42", status: "punctual" },
  { id: 2, name: "Elena Vasquez",  date: "2026-07-01", shift: "Mañana 06:00–14:00",  timestamp: "06:18:11", status: "tardy" },
  { id: 3, name: "David Chen",     date: "2026-07-01", shift: "Tarde 14:00–22:00",   timestamp: "—",        status: "absent" },
  { id: 4, name: "Priya Sharma",   date: "2026-07-01", shift: "Mañana 06:00–14:00",  timestamp: "05:58:07", status: "punctual" },
  { id: 5, name: "Tom Okafor",     date: "2026-07-01", shift: "Noche 22:00–06:00",   timestamp: "22:35:19", status: "tardy" },
  { id: 6, name: "Sofia Martínez", date: "2026-07-01", shift: "Tarde 14:00–22:00",   timestamp: "14:01:55", status: "punctual" },
  { id: 7, name: "Andre Beaumont", date: "2026-07-01", shift: "Mañana 06:00–14:00",  timestamp: "—",        status: "absent" },
  { id: 8, name: "Yuki Tanaka",    date: "2026-07-01", shift: "Tarde 14:00–22:00",   timestamp: "14:12:03", status: "tardy" },
];

const auditRows = [
  { id: 1, user: "admin@corp.com",      action: "Edición manual de asistencia",     target: "Elena Vasquez — 2026-07-01",           ts: "2026-07-01 09:14:32" },
  { id: 2, user: "supervisor@corp.com", action: "Turno asignado",                   target: "Zona B — Semana 27",                   ts: "2026-06-30 16:40:11" },
  { id: 3, user: "admin@corp.com",      action: "Reporte exportado (PDF)",          target: "Resumen mensual — Junio 2026",         ts: "2026-06-30 08:22:00" },
  { id: 4, user: "hr@corp.com",         action: "Perfil actualizado",               target: "David Chen — Ubicación reasignada",    ts: "2026-06-29 11:05:47" },
  { id: 5, user: "admin@corp.com",      action: "Plantilla de turno aplicada",      target: "Plantilla Jardinería — Zona A",        ts: "2026-06-28 13:30:22" },
  { id: 6, user: "supervisor@corp.com", action: "Área creada",                      target: "Campus Norte — Seguridad Perimetral",  ts: "2026-06-27 09:00:04" },
];

const reportRows = [
  { name: "Marcus Johnson", location: "Campus Norte",      area: "Áreas Verdes y Jardinería", total: 22, punctual: 18, tardy: 3, absent: 1, rate: "95.5%" },
  { name: "Elena Vasquez",  location: "Campus Norte",      area: "Seguridad Perimetral",      total: 22, punctual: 14, tardy: 7, absent: 1, rate: "86.4%" },
  { name: "David Chen",     location: "Campus Sur",        area: "Mantenimiento",             total: 22, punctual: 10, tardy: 5, absent: 7, rate: "68.2%" },
  { name: "Priya Sharma",   location: "Zona Industrial A", area: "Línea de Ensamble 1",       total: 22, punctual: 20, tardy: 2, absent: 0, rate: "100%" },
  { name: "Tom Okafor",     location: "Zona Industrial A", area: "Línea de Ensamble 2",       total: 22, punctual: 15, tardy: 6, absent: 1, rate: "90.9%" },
  { name: "Sofia Martínez", location: "Campus Norte",      area: "Áreas Verdes y Jardinería", total: 22, punctual: 19, tardy: 2, absent: 1, rate: "95.5%" },
];

type ShiftType = "morning" | "afternoon" | "night" | "off";
type DayShifts = { [day: number]: { worker: string; type: ShiftType }[] };

const calendarShifts: DayShifts = {
  1:  [{ worker: "M. Johnson",  type: "morning" }, { worker: "E. Vasquez",  type: "afternoon" }],
  2:  [{ worker: "P. Sharma",   type: "morning" }, { worker: "D. Chen",     type: "night" }],
  3:  [{ worker: "M. Johnson",  type: "off" }],
  5:  [{ worker: "T. Okafor",   type: "morning" }, { worker: "S. Martínez", type: "afternoon" }],
  8:  [{ worker: "M. Johnson",  type: "morning" }, { worker: "A. Beaumont", type: "morning" }],
  10: [{ worker: "Y. Tanaka",   type: "night" }],
  15: [{ worker: "P. Sharma",   type: "morning" }, { worker: "E. Vasquez",  type: "morning" }],
  20: [{ worker: "D. Chen",     type: "afternoon" }, { worker: "T. Okafor", type: "night" }],
  22: [{ worker: "M. Johnson",  type: "morning" }],
  29: [{ worker: "S. Martínez", type: "morning" }, { worker: "Y. Tanaka",   type: "afternoon" }],
};

const MONTH_NAMES = ["January","February","March","April","May","June","July","August","September","October","November","December"];
const DAY_LABELS  = ["Sun","Mon","Tue","Wed","Thu","Fri","Sat"];

// ─── Shared primitives ────────────────────────────────────────────────────────

function StatusPill({ status }: { status: string }) {
  if (status === "punctual") {
    return (
      <span className="inline-flex items-center gap-1 px-2 py-0.5 text-[11px] font-semibold rounded bg-emerald-50 text-emerald-700 border border-emerald-200">
        <CheckCircle2 size={10} />Punctual
      </span>
    );
  }
  if (status === "tardy") {
    return (
      <span className="inline-flex items-center gap-1 px-2 py-0.5 text-[11px] font-semibold rounded bg-amber-50 text-amber-700 border border-amber-200">
        <AlertCircle size={10} />Tardy
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1 px-2 py-0.5 text-[11px] font-semibold rounded bg-red-50 text-red-700 border border-red-200">
      <XCircle size={10} />Absent
    </span>
  );
}

function ShiftChip({ type }: { type: ShiftType }) {
  const cfg: Record<ShiftType, string> = {
    morning:   "bg-sky-100 text-sky-700",
    afternoon: "bg-amber-100 text-amber-700",
    night:     "bg-violet-100 text-violet-700",
    off:       "bg-slate-100 text-slate-500",
  };
  return (
    <span className={`text-[9px] font-semibold px-1.5 py-0.5 rounded ${cfg[type]} uppercase tracking-wide`}>
      {type}
    </span>
  );
}

function SelectField({ label, options }: { label: string; options: string[] }) {
  return (
    <div className="flex items-center gap-2">
      <span className="text-xs text-slate-500 whitespace-nowrap">{label}:</span>
      <div className="relative">
        <select className="appearance-none text-xs border border-slate-200 rounded px-2.5 py-1.5 pr-7 bg-white focus:outline-none focus:ring-2 focus:ring-blue-500 text-foreground min-w-[130px]">
          {options.map((o) => <option key={o}>{o}</option>)}
        </select>
        <ChevronDown size={11} className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-400 pointer-events-none" />
      </div>
    </div>
  );
}

// ─── Login ────────────────────────────────────────────────────────────────────

function LoginScreen({ onLogin, on403 }: { onLogin: () => void; on403: () => void }) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");

  return (
    <div className="min-h-screen bg-[#EEF2F7] flex items-center justify-center" style={{ fontFamily: "'Inter', sans-serif" }}>
      <div className="w-full max-w-sm">
        {/* Logo */}
        <div className="flex items-center justify-center gap-2.5 mb-8">
          <div className="w-8 h-8 bg-blue-600 rounded flex items-center justify-center">
            <Building2 size={15} className="text-white" />
          </div>
          <span className="text-[#0D1829] text-sm font-semibold tracking-widest uppercase">AttendControl</span>
        </div>

        <div className="bg-white border border-slate-200 shadow-sm rounded p-8">
          <div className="mb-7">
            <h1 className="text-lg font-semibold text-foreground mb-1">Iniciar Sesión</h1>
            <p className="text-slate-400 text-xs">Acceso restringido a personal autorizado.</p>
          </div>
          <div className="space-y-5">
            <div>
              <label className="block text-[11px] font-semibold text-slate-500 uppercase tracking-wider mb-1.5">Usuario</label>
              <div className="relative">
                <User size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
                <input
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  placeholder="admin@corp.com"
                  className="w-full pl-9 pr-3 py-2.5 border border-slate-200 rounded text-sm bg-slate-50 focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent transition-all"
                />
              </div>
            </div>
            <div>
              <label className="block text-[11px] font-semibold text-slate-500 uppercase tracking-wider mb-1.5">Contraseña</label>
              <div className="relative">
                <Lock size={14} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
                <input
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••••"
                  className="w-full pl-9 pr-3 py-2.5 border border-slate-200 rounded text-sm bg-slate-50 focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent transition-all"
                />
              </div>
            </div>
            <div className="flex items-center justify-between">
              <label className="flex items-center gap-2 text-xs text-slate-600 cursor-pointer select-none">
                <input type="checkbox" className="w-3.5 h-3.5 rounded-sm accent-blue-600" />
                Mantener sesión iniciada
              </label>
              <button className="text-xs text-blue-600 hover:underline">¿Olvidó su contraseña?</button>
            </div>
            <button
              onClick={onLogin}
              className="w-full bg-[#1A46C7] hover:bg-[#1538A8] active:bg-[#102e90] text-white py-2.5 rounded text-sm font-semibold tracking-wide transition-colors"
            >
              Ingresar
            </button>
            <button
              onClick={on403}
              className="w-full border border-slate-200 text-slate-400 py-2 rounded text-xs hover:bg-slate-50 transition-colors"
            >
              Vista previa — Error 403
            </button>
          </div>
        </div>
        <p className="text-center text-[11px] text-slate-400 mt-5">© 2026 AttendControl Corp. · v4.2.1</p>
      </div>
    </div>
  );
}

// ─── 403 ──────────────────────────────────────────────────────────────────────

function Error403Screen({ onBack }: { onBack: () => void }) {
  return (
    <div className="min-h-screen bg-[#EEF2F7] flex items-center justify-center">
      <div className="text-center max-w-sm px-6">
        <div className="w-16 h-16 bg-red-100 rounded-full flex items-center justify-center mx-auto mb-6 border border-red-200">
          <Shield size={26} className="text-red-600" />
        </div>
        <div className="text-[11px] font-mono font-bold text-red-400 tracking-[0.2em] uppercase mb-3">HTTP 403 · Prohibido</div>
        <h1 className="text-2xl font-semibold text-foreground mb-3">Rol No Autorizado</h1>
        <p className="text-slate-500 text-sm leading-relaxed mb-8">
          Su rol actual no cuenta con los permisos suficientes para acceder a este recurso. Comuníquese con el administrador del sistema para solicitar acceso.
        </p>
        <div className="flex items-center justify-center gap-3">
          <button
            onClick={onBack}
            className="inline-flex items-center gap-2 bg-[#1A46C7] hover:bg-[#1538A8] text-white px-5 py-2.5 rounded text-sm font-semibold transition-colors"
          >
            <ArrowLeft size={14} />
            Volver al Panel
          </button>
          <button className="text-slate-500 text-sm hover:underline">Contactar Soporte</button>
        </div>
      </div>
    </div>
  );
}

// ─── Sidebar ──────────────────────────────────────────────────────────────────

const navItems = [
  { id: "dashboard"   as Screen, label: "Panel Principal",   icon: LayoutDashboard },
  { id: "master-data" as Screen, label: "Datos Maestros",    icon: MapPin },
  { id: "shifts"      as Screen, label: "Prog. de Turnos",   icon: CalendarDays },
  { id: "attendance"  as Screen, label: "Registro Asist.",   icon: ClipboardList },
  { id: "audit"       as Screen, label: "Auditoría",         icon: Shield },
  { id: "reports"     as Screen, label: "Reportes",          icon: BarChart2 },
];

function Sidebar({ active, onChange, onLogout }: { active: Screen; onChange: (s: Screen) => void; onLogout: () => void }) {
  return (
    <aside className="w-52 flex-shrink-0 bg-[#0D1829] flex flex-col h-screen sticky top-0 z-20">
      <div className="px-4 py-4 border-b border-white/5">
        <div className="flex items-center gap-2.5">
          <div className="w-7 h-7 bg-blue-500 rounded flex items-center justify-center">
            <Building2 size={13} className="text-white" />
          </div>
          <div>
            <div className="text-white text-xs font-semibold tracking-wide">AttendControl</div>
            <div className="text-slate-500 text-[10px]">Admin Panel v4.2</div>
          </div>
        </div>
      </div>

      <nav className="flex-1 px-2.5 py-4 space-y-0.5 overflow-y-auto">
        <div className="text-[10px] font-semibold text-slate-600 uppercase tracking-widest px-3 mb-3">Navegación</div>
        {navItems.map(({ id, label, icon: Icon }) => (
          <button
            key={id}
            onClick={() => onChange(id)}
            className={`w-full flex items-center gap-3 px-3 py-2.5 rounded text-sm transition-colors text-left ${
              active === id
                ? "bg-blue-600 text-white"
                : "text-slate-400 hover:bg-white/5 hover:text-slate-200"
            }`}
          >
            <Icon size={14} className="flex-shrink-0" />
            <span className="text-[13px]">{label}</span>
          </button>
        ))}
      </nav>

      <div className="px-2.5 py-3 border-t border-white/5 space-y-0.5">
        <button className="w-full flex items-center gap-3 px-3 py-2.5 rounded text-slate-500 hover:bg-white/5 hover:text-slate-300 text-sm transition-colors">
          <Settings size={14} />
          <span className="text-[13px]">Configuración</span>
        </button>
        <button
          onClick={onLogout}
          className="w-full flex items-center gap-3 px-3 py-2.5 rounded text-slate-500 hover:bg-red-900/30 hover:text-red-400 text-sm transition-colors"
        >
          <LogOut size={14} />
          <span className="text-[13px]">Cerrar Sesión</span>
        </button>
      </div>
    </aside>
  );
}

// ─── Top navbar ───────────────────────────────────────────────────────────────

const screenTitles: Record<Screen, string> = {
  login:        "Iniciar Sesión",
  error403:     "Error",
  dashboard:    "Panel Principal",
  "master-data":"Datos Maestros — Ubicaciones y Áreas",
  shifts:       "Programación de Turnos",
  attendance:   "Registro de Asistencia",
  audit:        "Auditoría del Sistema",
  reports:      "Reportes y Exportación",
};

function TopNavbar({ active }: { active: Screen }) {
  return (
    <header className="h-12 bg-white border-b border-slate-200 flex items-center justify-between px-6 flex-shrink-0 z-10">
      <div className="flex items-center gap-2 text-sm">
        <span className="text-slate-400 text-xs">AttendControl</span>
        <span className="text-slate-300 text-xs">/</span>
        <span className="font-medium text-foreground text-xs">{screenTitles[active]}</span>
      </div>
      <div className="flex items-center gap-5">
        <button className="relative text-slate-400 hover:text-slate-600 transition-colors">
          <Bell size={16} />
          <span className="absolute -top-1 -right-1 w-3.5 h-3.5 bg-red-500 rounded-full text-white text-[9px] flex items-center justify-center font-bold leading-none">3</span>
        </button>
        <div className="flex items-center gap-2.5">
          <div className="w-7 h-7 rounded-full bg-blue-600 flex items-center justify-center text-white text-xs font-semibold">AK</div>
          <div>
            <div className="text-xs font-semibold text-foreground leading-none">Ahmad Karim</div>
            <div className="text-[10px] text-slate-400 leading-none mt-0.5">Superadministrador</div>
          </div>
        </div>
      </div>
    </header>
  );
}

// ─── Dashboard ────────────────────────────────────────────────────────────────

function DashboardScreen() {
  return (
    <div className="p-6 space-y-5">
      {/* Alert cards */}
      <div>
        <div className="text-[11px] font-semibold text-slate-400 uppercase tracking-widest mb-3">Alertas Activas del Sistema</div>
        <div className="grid grid-cols-3 gap-4">
          <div className="bg-amber-50 border border-amber-200 rounded p-4 flex items-start gap-3">
            <div className="w-9 h-9 bg-amber-200 rounded flex items-center justify-center flex-shrink-0 mt-0.5">
              <MapPin size={16} className="text-amber-700" />
            </div>
            <div>
              <div className="text-[10px] font-bold text-amber-600 uppercase tracking-widest mb-0.5">Asignación de Área</div>
              <div className="text-3xl font-bold text-amber-900 font-mono leading-none mb-1">7</div>
              <div className="text-xs text-amber-700">Trabajadores sin área asignada</div>
              <button className="text-[10px] text-amber-600 hover:underline mt-2 block">Ver trabajadores afectados →</button>
            </div>
          </div>
          <div className="bg-red-50 border border-red-200 rounded p-4 flex items-start gap-3">
            <div className="w-9 h-9 bg-red-200 rounded flex items-center justify-center flex-shrink-0 mt-0.5">
              <Clock size={16} className="text-red-700" />
            </div>
            <div>
              <div className="text-[10px] font-bold text-red-600 uppercase tracking-widest mb-0.5">Llegadas Tardías</div>
              <div className="text-3xl font-bold text-red-900 font-mono leading-none mb-1">12</div>
              <div className="text-xs text-red-700">Trabajadores con más de 2 horas de retraso</div>
              <button className="text-[10px] text-red-600 hover:underline mt-2 block">Ver registro de asistencia →</button>
            </div>
          </div>
          <div className="bg-orange-50 border border-orange-200 rounded p-4 flex items-start gap-3">
            <div className="w-9 h-9 bg-orange-200 rounded flex items-center justify-center flex-shrink-0 mt-0.5">
              <UserX size={16} className="text-orange-700" />
            </div>
            <div>
              <div className="text-[10px] font-bold text-orange-600 uppercase tracking-widest mb-0.5">Salida sin Registrar</div>
              <div className="text-3xl font-bold text-orange-900 font-mono leading-none mb-1">5</div>
              <div className="text-xs text-orange-700">Registros sin marca de salida</div>
              <button className="text-[10px] text-orange-600 hover:underline mt-2 block">Resolver registros →</button>
            </div>
          </div>
        </div>
      </div>

      {/* KPIs */}
      <div className="grid grid-cols-4 gap-4">
        {[
          { label: "Total Trabajadores", value: "248",   sub: "+3 registrados esta semana",      color: "text-foreground" },
          { label: "Presentes Hoy",      value: "194",   sub: "Tasa de asistencia del 78.2%",     color: "text-emerald-600" },
          { label: "De Licencia",        value: "18",    sub: "7.3% del total de trabajadores",   color: "text-slate-500" },
          { label: "Ingreso Promedio",   value: "06:04", sub: "4 min antes del inicio del turno", color: "text-blue-600" },
        ].map((k) => (
          <div key={k.label} className="bg-white border border-slate-200 rounded p-4">
            <div className="text-[10px] font-semibold text-slate-400 uppercase tracking-widest mb-2">{k.label}</div>
            <div className={`text-2xl font-bold font-mono mb-1 ${k.color}`}>{k.value}</div>
            <div className="text-xs text-slate-400">{k.sub}</div>
          </div>
        ))}
      </div>

      {/* Chart + recent activity */}
      <div className="grid grid-cols-5 gap-4">
        {/* Chart */}
        <div className="col-span-3 bg-white border border-slate-200 rounded p-5">
          <div className="flex items-center justify-between mb-4">
            <div>
              <div className="text-sm font-semibold text-foreground">Resumen Semanal de Asistencia</div>
              <div className="text-xs text-slate-400 mt-0.5">26 Jun – 2 Jul, 2026</div>
            </div>
            <div className="flex items-center gap-4 text-xs text-slate-500">
              <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded-sm bg-emerald-500 inline-block" />Puntual</span>
              <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded-sm bg-amber-400 inline-block" />Tardanza</span>
              <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded-sm bg-red-400 inline-block" />Ausente</span>
            </div>
          </div>
          <ResponsiveContainer width="100%" height={200}>
            <BarChart data={weeklyChartData} barSize={14} barGap={2}>
              <CartesianGrid strokeDasharray="3 3" stroke="#f1f5f9" vertical={false} />
              <XAxis dataKey="day" tick={{ fontSize: 11, fill: "#94a3b8" }} axisLine={false} tickLine={false} />
              <YAxis tick={{ fontSize: 11, fill: "#94a3b8" }} axisLine={false} tickLine={false} />
              <Tooltip
                contentStyle={{ fontSize: 12, borderRadius: 4, border: "1px solid #e2e8f0", boxShadow: "0 2px 8px rgba(0,0,0,0.08)" }}
                cursor={{ fill: "rgba(0,0,0,0.03)" }}
              />
              <Bar dataKey="punctual" fill="#10b981" radius={[2, 2, 0, 0]} />
              <Bar dataKey="tardy"    fill="#f59e0b" radius={[2, 2, 0, 0]} />
              <Bar dataKey="absent"   fill="#ef4444" radius={[2, 2, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </div>

        {/* Recent activity */}
        <div className="col-span-2 bg-white border border-slate-200 rounded p-5">
          <div className="text-sm font-semibold text-foreground mb-4">Actividad Reciente</div>
          <div className="space-y-0">
            {auditRows.map((row, i) => (
              <div key={row.id} className={`flex gap-3 py-2.5 ${i < auditRows.length - 1 ? "border-b border-slate-100" : ""}`}>
                <div className="w-1.5 h-1.5 rounded-full bg-blue-400 flex-shrink-0 mt-1.5" />
                <div className="flex-1 min-w-0">
                  <div className="text-xs text-foreground font-medium truncate">{row.action}</div>
                  <div className="text-[10px] text-slate-400 truncate">{row.target}</div>
                  <div className="text-[10px] font-mono text-slate-400 mt-0.5">{row.ts}</div>
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}

// ─── Master Data ──────────────────────────────────────────────────────────────

function MasterDataScreen() {
  const locations = [
    { id: "L01", name: "Campus Norte",     areas: 4, workers: 62 },
    { id: "L02", name: "Campus Sur",       areas: 3, workers: 45 },
    { id: "L03", name: "Zona Industrial A", areas: 6, workers: 88 },
    { id: "L04", name: "Zona Industrial B", areas: 5, workers: 53 },
  ];
  const areas = [
    { id: "A01", location: "Campus Norte",      name: "Áreas Verdes y Jardinería", supervisor: "F. Rodrigues", workers: 18 },
    { id: "A02", location: "Campus Norte",      name: "Seguridad Perimetral",      supervisor: "J. Osei",      workers: 12 },
    { id: "A03", location: "Campus Sur",        name: "Mantenimiento",             supervisor: "R. Patel",     workers: 24 },
    { id: "A04", location: "Zona Industrial A", name: "Línea de Ensamble 1",       supervisor: "C. Kim",       workers: 30 },
    { id: "A05", location: "Zona Industrial A", name: "Línea de Ensamble 2",       supervisor: "N. Diallo",    workers: 28 },
    { id: "A06", location: "Zona Industrial B", name: "Operaciones de Almacén",    supervisor: "M. Leblanc",   workers: 35 },
  ];

  return (
    <div className="p-6 space-y-5">
      <div className="grid grid-cols-2 gap-5">
        <div className="bg-white border border-slate-200 rounded overflow-hidden">
          <div className="flex items-center justify-between px-5 py-3.5 border-b border-slate-200">
            <div>
              <div className="text-sm font-semibold text-foreground">Ubicaciones</div>
              <div className="text-xs text-slate-400 mt-0.5">{locations.length} sedes registradas</div>
            </div>
            <button className="inline-flex items-center gap-1.5 text-xs bg-blue-600 hover:bg-blue-700 text-white px-3 py-1.5 rounded transition-colors">
              <Plus size={12} />Agregar Ubicación
            </button>
          </div>
          <table className="w-full">
            <thead>
              <tr className="border-b border-slate-100 bg-slate-50">
                <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-2.5">ID</th>
                <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-3 py-2.5">Nombre</th>
                <th className="text-right text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-2.5">Áreas</th>
                <th className="text-right text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-2.5">Personal</th>
              </tr>
            </thead>
            <tbody>
              {locations.map((l) => (
                <tr key={l.id} className="border-b border-slate-50 hover:bg-slate-50 transition-colors">
                  <td className="px-5 py-3 font-mono text-xs text-slate-400">{l.id}</td>
                  <td className="px-3 py-3 text-sm font-medium text-foreground">{l.name}</td>
                  <td className="px-4 py-3 text-right font-mono text-sm text-slate-600">{l.areas}</td>
                  <td className="px-5 py-3 text-right font-mono text-sm font-semibold text-foreground">{l.workers}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="bg-white border border-slate-200 rounded overflow-hidden">
          <div className="flex items-center justify-between px-5 py-3.5 border-b border-slate-200">
            <div>
              <div className="text-sm font-semibold text-foreground">Áreas</div>
              <div className="text-xs text-slate-400 mt-0.5">{areas.length} áreas operativas</div>
            </div>
            <button className="inline-flex items-center gap-1.5 text-xs bg-blue-600 hover:bg-blue-700 text-white px-3 py-1.5 rounded transition-colors">
              <Plus size={12} />Agregar Área
            </button>
          </div>
          <table className="w-full">
            <thead>
              <tr className="border-b border-slate-100 bg-slate-50">
                <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-2.5">Área</th>
                <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-3 py-2.5">Ubicación</th>
                <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-3 py-2.5">Supervisor</th>
                <th className="text-right text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-2.5">Personal</th>
              </tr>
            </thead>
            <tbody>
              {areas.map((a) => (
                <tr key={a.id} className="border-b border-slate-50 hover:bg-slate-50 transition-colors">
                  <td className="px-5 py-3">
                    <div className="text-sm font-medium text-foreground">{a.name}</div>
                    <div className="font-mono text-[10px] text-slate-400">{a.id}</div>
                  </td>
                  <td className="px-3 py-3 text-xs text-slate-500">{a.location}</td>
                  <td className="px-3 py-3 text-xs text-slate-600 font-medium">{a.supervisor}</td>
                  <td className="px-5 py-3 text-right font-mono text-sm text-foreground font-semibold">{a.workers}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}

// ─── Shift Scheduling ─────────────────────────────────────────────────────────

function ShiftsScreen() {
  const [year, setYear]         = useState(2026);
  const [month, setMonth]       = useState(6);
  const [showModal, setShowModal] = useState(false);
  const [note, setNote]         = useState("");
  const [template, setTemplate] = useState("Gardening Template");

  const daysInMonth = new Date(year, month + 1, 0).getDate();
  const firstDay    = new Date(year, month, 1).getDay();
  const totalCells  = Math.ceil((firstDay + daysInMonth) / 7) * 7;

  function prevMonth() {
    if (month === 0) { setMonth(11); setYear((y) => y - 1); }
    else setMonth((m) => m - 1);
  }
  function nextMonth() {
    if (month === 11) { setMonth(0); setYear((y) => y + 1); }
    else setMonth((m) => m + 1);
  }

  const todayDay   = 2;
  const todayMonth = 6;
  const todayYear  = 2026;

  return (
    <div className="p-6 space-y-4 relative">
      {/* Toolbar */}
      <div className="bg-white border border-slate-200 rounded px-5 py-3 flex items-center justify-between gap-4 flex-wrap">
        <div className="flex items-center gap-4">
          <div className="flex items-center gap-1.5">
            <button onClick={prevMonth} className="p-1.5 hover:bg-slate-100 rounded transition-colors">
              <ChevronLeft size={15} className="text-slate-600" />
            </button>
            <span className="text-sm font-semibold text-foreground w-[160px] text-center tabular-nums">
              {MONTH_NAMES[month]} {year}
            </span>
            <button onClick={nextMonth} className="p-1.5 hover:bg-slate-100 rounded transition-colors">
              <ChevronRight size={15} className="text-slate-600" />
            </button>
          </div>
          <div className="h-5 w-px bg-slate-200" />
          <div className="flex items-center gap-2">
            <span className="text-xs text-slate-500">Aplicar Plantilla:</span>
            <div className="relative">
              <select
                value={template}
                onChange={(e) => setTemplate(e.target.value)}
                className="appearance-none text-xs border border-slate-200 rounded px-3 py-1.5 pr-7 bg-white focus:outline-none focus:ring-2 focus:ring-blue-500 text-foreground"
              >
                <option>Plantilla Jardinería</option>
                <option>Plantilla Seguridad</option>
                <option>Plantilla Mantenimiento</option>
                <option>Plantilla Manufactura A</option>
              </select>
              <ChevronDown size={11} className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-400 pointer-events-none" />
            </div>
            <button
              onClick={() => setShowModal(true)}
              className="text-xs bg-blue-600 hover:bg-blue-700 text-white px-3 py-1.5 rounded transition-colors font-medium"
            >
              Aplicar al Mes
            </button>
          </div>
        </div>
        <div className="flex items-center gap-4 text-xs text-slate-500">
          <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded bg-sky-200 inline-block" />Mañana</span>
          <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded bg-amber-200 inline-block" />Tarde</span>
          <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded bg-violet-200 inline-block" />Noche</span>
          <span className="flex items-center gap-1.5"><span className="w-2.5 h-2.5 rounded bg-slate-200 inline-block" />Descanso</span>
        </div>
      </div>

      {/* Calendar grid */}
      <div className="bg-white border border-slate-200 rounded overflow-hidden">
        <div className="grid grid-cols-7 border-b border-slate-200">
          {DAY_LABELS.map((d) => (
            <div
              key={d}
              className={`py-2.5 text-center text-[10px] font-bold uppercase tracking-widest ${
                d === "Sun" || d === "Sat" ? "text-slate-400 bg-slate-50" : "text-slate-500"
              }`}
            >
              {d}
            </div>
          ))}
        </div>
        <div className="grid grid-cols-7">
          {Array.from({ length: totalCells }).map((_, idx) => {
            const day       = idx - firstDay + 1;
            const isValid   = day >= 1 && day <= daysInMonth;
            const isToday   = isValid && day === todayDay && month === todayMonth && year === todayYear;
            const isWeekend = idx % 7 === 0 || idx % 7 === 6;
            const shifts    = isValid ? calendarShifts[day] : undefined;
            const col       = idx % 7;
            const hasRightBorder = col < 6;

            return (
              <div
                key={idx}
                className={`min-h-[90px] p-2 border-b border-slate-100 ${hasRightBorder ? "border-r border-slate-100" : ""} ${
                  !isValid     ? "bg-slate-50/60" :
                  isWeekend    ? "bg-slate-50/80 hover:bg-amber-50/50" :
                  "bg-white hover:bg-blue-50/40"
                } transition-colors cursor-pointer`}
              >
                {isValid && (
                  <>
                    <div
                      className={`text-xs font-mono font-semibold w-5 h-5 flex items-center justify-center rounded mb-1.5 ${
                        isToday ? "bg-blue-600 text-white" : isWeekend ? "text-slate-400" : "text-slate-600"
                      }`}
                    >
                      {day}
                    </div>
                    {shifts && (
                      <div className="space-y-1">
                        {shifts.map((s, i) => (
                          <div key={i} className="flex items-center gap-1 flex-wrap">
                            <span className="text-[9px] text-slate-500 leading-none truncate max-w-[64px]">{s.worker}</span>
                            <ShiftChip type={s.type} />
                          </div>
                        ))}
                      </div>
                    )}
                  </>
                )}
              </div>
            );
          })}
        </div>
      </div>

      {/* Shift Assignment Alert Modal */}
      {showModal && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded shadow-2xl border border-slate-200 w-[500px]">
            <div className="flex items-center justify-between px-6 py-4 border-b border-slate-200">
              <div className="flex items-center gap-3">
                <div className="w-8 h-8 bg-amber-100 rounded flex items-center justify-center">
                  <AlertTriangle size={15} className="text-amber-600" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold text-foreground">Alerta de Asignación de Turno</h3>
                  <p className="text-[10px] text-slate-400 mt-0.5">La anulación del día de descanso requiere justificación</p>
                </div>
              </div>
              <button
                onClick={() => { setShowModal(false); setNote(""); }}
                className="text-slate-400 hover:text-slate-600 transition-colors"
              >
                <X size={16} />
              </button>
            </div>

            <div className="px-6 py-5 space-y-4">
              <div className="bg-amber-50 border border-amber-200 rounded px-4 py-3.5">
                <p className="text-sm text-amber-800 leading-relaxed">
                  <span className="font-semibold">Advertencia:</span> Está asignando la <em className="font-medium">"{template}"</em> a trabajadores en su día de descanso designado (domingo, 6 Jul 2026). Esta acción anula la política estándar de días de descanso y quedará registrada permanentemente en el registro de auditoría.
                </p>
              </div>

              <div>
                <label className="block text-[11px] font-semibold text-slate-500 uppercase tracking-wider mb-1.5">
                  Nota Explicativa <span className="text-red-500">*</span>
                </label>
                <textarea
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder="Justifique detalladamente la anulación del día de descanso. Incluya la necesidad operativa, la referencia a la cadena de aprobación y el número de trabajadores afectados..."
                  rows={5}
                  className="w-full border border-slate-200 rounded px-3 py-2.5 text-sm resize-none focus:outline-none focus:ring-2 focus:ring-blue-500 bg-slate-50 placeholder-slate-400"
                />
                <div className="flex items-center justify-between mt-1">
                  <p className="text-[10px] text-slate-400">Esta nota quedará registrada permanentemente en la auditoría.</p>
                  <p className="text-[10px] text-slate-400 font-mono">{note.length}/500</p>
                </div>
              </div>
            </div>

            <div className="flex items-center justify-end gap-3 px-6 py-4 border-t border-slate-200 bg-slate-50 rounded-b">
              <button
                onClick={() => { setShowModal(false); setNote(""); }}
                className="px-4 py-2 text-sm text-slate-600 border border-slate-200 rounded hover:bg-slate-100 transition-colors"
              >
                Cancelar
              </button>
              <button
                onClick={() => { setShowModal(false); setNote(""); }}
                disabled={!note.trim()}
                className="px-4 py-2 text-sm bg-blue-600 hover:bg-blue-700 text-white rounded transition-colors disabled:opacity-40 disabled:cursor-not-allowed font-medium"
              >
                Guardar Asignación
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

// ─── Attendance Logs ──────────────────────────────────────────────────────────

type AttendanceRow = typeof attendanceRows[0];

function AttendanceScreen() {
  const [editRow,       setEditRow]       = useState<AttendanceRow | null>(null);
  const [overrideTime,  setOverrideTime]  = useState("");
  const [justification, setJustification] = useState("");
  const [search,        setSearch]        = useState("");
  const [statusFilter,  setStatusFilter]  = useState("all");

  const filtered = attendanceRows.filter((row) => {
    const matchSearch = row.name.toLowerCase().includes(search.toLowerCase());
    const matchStatus = statusFilter === "all" || row.status === statusFilter;
    return matchSearch && matchStatus;
  });

  function openEdit(row: AttendanceRow) {
    setEditRow(row);
    setOverrideTime(row.timestamp === "—" ? "" : row.timestamp);
    setJustification("");
  }

  return (
    <div className="p-6 space-y-4 relative">
      {/* Filter bar */}
      <div className="bg-white border border-slate-200 rounded px-5 py-3 flex items-center gap-4 flex-wrap">
        <div className="relative">
          <Search size={13} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Buscar trabajador..."
            className="pl-8 pr-3 py-1.5 text-xs border border-slate-200 rounded bg-slate-50 focus:outline-none focus:ring-2 focus:ring-blue-500 w-48"
          />
        </div>
        <div className="flex items-center gap-2">
          <span className="text-xs text-slate-500">Date:</span>
          <input
            type="date"
            defaultValue="2026-07-01"
            className="text-xs border border-slate-200 rounded px-2.5 py-1.5 focus:outline-none focus:ring-2 focus:ring-blue-500 bg-white"
          />
        </div>
        <div className="flex items-center gap-2">
          <span className="text-xs text-slate-500">Estado:</span>
          <div className="relative">
            <select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="appearance-none text-xs border border-slate-200 rounded px-2.5 py-1.5 pr-7 bg-white focus:outline-none focus:ring-2 focus:ring-blue-500 text-foreground"
            >
              <option value="all">Todos</option>
              <option value="punctual">Puntual</option>
              <option value="tardy">Tardanza</option>
              <option value="absent">Ausente</option>
            </select>
            <ChevronDown size={11} className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-400 pointer-events-none" />
          </div>
        </div>
        <div className="ml-auto flex items-center gap-3">
          <span className="text-xs font-mono text-slate-400">{filtered.length} registros</span>
          <button className="inline-flex items-center gap-1.5 text-xs border border-slate-200 rounded px-3 py-1.5 text-slate-600 hover:bg-slate-50 transition-colors">
            <RefreshCw size={11} />Actualizar
          </button>
        </div>
      </div>

      {/* Table */}
      <div className="bg-white border border-slate-200 rounded overflow-hidden">
        <table className="w-full">
          <thead>
            <tr className="border-b border-slate-200 bg-slate-50">
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-3">Trabajador</th>
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-3">Fecha</th>
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-3">Turno</th>
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-3">Marca de Tiempo</th>
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-3">Estado</th>
              <th className="text-right text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-3">Acciones</th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((row) => {
              const initials = row.name.split(" ").map((n) => n[0]).join("").slice(0, 2);
              return (
                <tr key={row.id} className="border-b border-slate-100 hover:bg-slate-50/80 transition-colors">
                  <td className="px-5 py-3">
                    <div className="flex items-center gap-2.5">
                      <div className="w-6 h-6 rounded-full bg-blue-100 flex items-center justify-center flex-shrink-0">
                        <span className="text-blue-600 text-[9px] font-bold">{initials}</span>
                      </div>
                      <span className="text-sm font-medium text-foreground">{row.name}</span>
                    </div>
                  </td>
                  <td className="px-4 py-3 font-mono text-xs text-slate-500">{row.date}</td>
                  <td className="px-4 py-3 text-xs text-slate-600">{row.shift}</td>
                  <td className="px-4 py-3 font-mono text-sm text-foreground font-medium">{row.timestamp}</td>
                  <td className="px-4 py-3"><StatusPill status={row.status} /></td>
                  <td className="px-5 py-3 text-right">
                    <button
                      onClick={() => openEdit(row)}
                      className="inline-flex items-center gap-1.5 text-xs text-blue-600 hover:text-blue-800 border border-blue-200 hover:border-blue-400 hover:bg-blue-50 px-2.5 py-1 rounded transition-colors"
                    >
                      <Edit2 size={11} />Editar
                    </button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      {/* Manual Adjustment Modal */}
      {editRow && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white rounded shadow-2xl border border-slate-200 w-[540px]">
            <div className="flex items-center justify-between px-6 py-4 border-b border-slate-200">
              <div className="flex items-center gap-3">
                <div className="w-8 h-8 bg-blue-100 rounded flex items-center justify-center">
                  <Edit2 size={14} className="text-blue-600" />
                </div>
                <div>
                  <h3 className="text-sm font-semibold text-foreground">Ajuste Manual de Asistencia</h3>
                  <p className="text-[10px] text-slate-400 mt-0.5">Editando registro de {editRow.name}</p>
                </div>
              </div>
              <button onClick={() => setEditRow(null)} className="text-slate-400 hover:text-slate-600 transition-colors">
                <X size={16} />
              </button>
            </div>

            <div className="px-6 py-5 space-y-4">
              {/* Record summary */}
              <div className="grid grid-cols-3 gap-3 bg-slate-50 border border-slate-200 rounded p-3">
                <div>
                  <div className="text-[10px] text-slate-400 uppercase tracking-wider mb-0.5">Trabajador</div>
                  <div className="text-xs font-semibold text-foreground">{editRow.name}</div>
                </div>
                <div>
                  <div className="text-[10px] text-slate-400 uppercase tracking-wider mb-0.5">Fecha</div>
                  <div className="text-xs font-mono text-foreground">{editRow.date}</div>
                </div>
                <div>
                  <div className="text-[10px] text-slate-400 uppercase tracking-wider mb-1">Estado Actual</div>
                  <StatusPill status={editRow.status} />
                </div>
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-[11px] font-semibold text-slate-500 uppercase tracking-wider mb-1.5">
                    Anular Hora de Entrada
                  </label>
                  <input
                    type="time"
                    value={overrideTime}
                    onChange={(e) => setOverrideTime(e.target.value)}
                    className="w-full border border-slate-200 rounded px-3 py-2.5 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-blue-500 bg-slate-50"
                  />
                </div>
                <div>
                  <label className="block text-[11px] font-semibold text-slate-500 uppercase tracking-wider mb-1.5">
                    Nuevo Estado
                  </label>
                  <div className="relative">
                    <select className="appearance-none w-full border border-slate-200 rounded px-3 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-blue-500 bg-slate-50 pr-8 text-foreground">
                      <option>Puntual</option>
                      <option>Tardanza</option>
                      <option>Ausente</option>
                    </select>
                    <ChevronDown size={12} className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 pointer-events-none" />
                  </div>
                </div>
              </div>

              <div>
                <label className="block text-[11px] font-semibold text-slate-500 uppercase tracking-wider mb-1.5">
                  Justificación de Edición Manual <span className="text-red-500">*</span>
                </label>
                <textarea
                  value={justification}
                  onChange={(e) => setJustification(e.target.value)}
                  placeholder="Proporcione una justificación completa para esta corrección. Incluya el motivo de la discrepancia (ej. error del sistema, fallo biométrico, confirmación del supervisor), referencias a documentos de respaldo y la autoridad que aprueba el cambio. Este registro es inmutable una vez guardado."
                  rows={6}
                  className="w-full border border-slate-200 rounded px-3 py-2.5 text-sm resize-none focus:outline-none focus:ring-2 focus:ring-blue-500 bg-slate-50 placeholder-slate-400"
                />
                <div className="flex items-center justify-between mt-1">
                  <p className="text-[10px] text-slate-400">Obligatorio. Registrado permanentemente en auditoría — no editable después de guardar.</p>
                  <p className="text-[10px] font-mono text-slate-400">{justification.length}/1000</p>
                </div>
              </div>
            </div>

            <div className="flex items-center justify-end gap-3 px-6 py-4 border-t border-slate-200 bg-slate-50 rounded-b">
              <button
                onClick={() => setEditRow(null)}
                className="px-4 py-2 text-sm text-slate-600 border border-slate-200 rounded hover:bg-slate-100 transition-colors"
              >
                Cancelar
              </button>
              <button
                disabled={!justification.trim()}
                onClick={() => setEditRow(null)}
                className="px-4 py-2 text-sm bg-blue-600 hover:bg-blue-700 text-white rounded transition-colors disabled:opacity-40 disabled:cursor-not-allowed font-semibold"
              >
                Guardar Cambios
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

// ─── Audit Trails ─────────────────────────────────────────────────────────────

function AuditScreen() {
  return (
    <div className="p-6 space-y-4">
      <div className="bg-white border border-slate-200 rounded overflow-hidden">
        <div className="flex items-center justify-between px-5 py-3.5 border-b border-slate-200">
          <div>
            <div className="text-sm font-semibold text-foreground">Registro de Auditoría del Sistema</div>
            <div className="text-xs text-slate-400 mt-0.5">Todas las acciones administrativas quedan registradas permanentemente</div>
          </div>
          <div className="flex items-center gap-3">
            <div className="relative">
              <Search size={13} className="absolute left-2.5 top-1/2 -translate-y-1/2 text-slate-400" />
              <input
                placeholder="Buscar en auditoría..."
                className="pl-8 pr-3 py-1.5 text-xs border border-slate-200 rounded bg-slate-50 focus:outline-none focus:ring-2 focus:ring-blue-500 w-52"
              />
            </div>
            <button className="inline-flex items-center gap-1.5 text-xs border border-slate-200 rounded px-3 py-1.5 text-slate-600 hover:bg-slate-50 transition-colors">
              <Download size={12} />Exportar
            </button>
          </div>
        </div>
        <table className="w-full">
          <thead>
            <tr className="border-b border-slate-100 bg-slate-50">
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-3">Fecha / Hora</th>
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-3">Usuario</th>
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-3">Acción</th>
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-3">Objetivo / Detalle</th>
            </tr>
          </thead>
          <tbody>
            {auditRows.map((row) => (
              <tr key={row.id} className="border-b border-slate-100 hover:bg-slate-50 transition-colors">
                <td className="px-5 py-3 font-mono text-xs text-slate-500 whitespace-nowrap">{row.ts}</td>
                <td className="px-4 py-3 text-xs text-blue-600 font-semibold">{row.user}</td>
                <td className="px-4 py-3 text-sm text-foreground">{row.action}</td>
                <td className="px-5 py-3 text-xs text-slate-500">{row.target}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

// ─── Reports ──────────────────────────────────────────────────────────────────

function ReportsScreen() {
  return (
    <div className="p-6 space-y-4">
      {/* Filter + export bar */}
      <div className="bg-white border border-slate-200 rounded px-5 py-3.5 flex items-center gap-3 flex-wrap">
        <SelectField label="Período"    options={["Mensual","Diario","Semanal","Anual"]} />
        <SelectField label="Ubicación"  options={["Todas las Ubicaciones","Campus Norte","Campus Sur","Zona Industrial A","Zona Industrial B"]} />
        <SelectField label="Área"       options={["Todas las Áreas","Áreas Verdes y Jardinería","Seguridad Perimetral","Mantenimiento","Línea de Ensamble 1","Línea de Ensamble 2"]} />
        <SelectField label="Trabajador" options={["Todos los Trabajadores","Marcus Johnson","Elena Vasquez","David Chen","Priya Sharma","Tom Okafor"]} />

        <div className="ml-auto flex items-center gap-2.5">
          <button className="inline-flex items-center gap-2 bg-emerald-600 hover:bg-emerald-700 active:bg-emerald-800 text-white px-4 py-2 rounded text-sm font-semibold transition-colors shadow-sm">
            <FileSpreadsheet size={15} />
            Exportar a Excel
          </button>
          <button className="inline-flex items-center gap-2 bg-red-600 hover:bg-red-700 active:bg-red-800 text-white px-4 py-2 rounded text-sm font-semibold transition-colors shadow-sm">
            <FileText size={15} />
            Exportar a PDF
          </button>
        </div>
      </div>

      {/* Summary KPIs */}
      <div className="grid grid-cols-4 gap-4">
        {[
          { label: "Período del Reporte",      value: "Junio 2026", sub: "22 días laborables" },
          { label: "Tasa Promedio Asist.",   value: "89.4%",      sub: "En todas las ubicaciones" },
          { label: "Total Ausencias",        value: "11",         sub: "Suma de todos los trabajadores" },
          { label: "Total Tardanzas",        value: "25",         sub: "Llegadas tardías este mes" },
        ].map((k) => (
          <div key={k.label} className="bg-white border border-slate-200 rounded p-4">
            <div className="text-[10px] font-semibold text-slate-400 uppercase tracking-widest mb-1.5">{k.label}</div>
            <div className="text-2xl font-bold text-foreground font-mono mb-1">{k.value}</div>
            <div className="text-xs text-slate-400">{k.sub}</div>
          </div>
        ))}
      </div>

      {/* Report table */}
      <div className="bg-white border border-slate-200 rounded overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-200">
          <div className="text-sm font-semibold text-foreground">Resumen Mensual de Asistencia — Junio 2026</div>
          <div className="text-xs text-slate-400 mt-0.5">Filtros: Todas las Ubicaciones · Todas las Áreas · Todos los Trabajadores</div>
        </div>
        <table className="w-full">
          <thead>
            <tr className="border-b border-slate-200 bg-slate-50">
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-3">Trabajador</th>
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-3">Ubicación</th>
              <th className="text-left text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-3">Área</th>
              <th className="text-center text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-4 py-3">Total</th>
              <th className="text-center text-[10px] font-semibold text-emerald-600 uppercase tracking-wider px-3 py-3">Puntual</th>
              <th className="text-center text-[10px] font-semibold text-amber-600 uppercase tracking-wider px-3 py-3">Tardanza</th>
              <th className="text-center text-[10px] font-semibold text-red-600 uppercase tracking-wider px-3 py-3">Ausente</th>
              <th className="text-right text-[10px] font-semibold text-slate-400 uppercase tracking-wider px-5 py-3">Tasa</th>
            </tr>
          </thead>
          <tbody>
            {reportRows.map((row) => (
              <tr key={row.name} className="border-b border-slate-100 hover:bg-slate-50 transition-colors">
                <td className="px-5 py-3 text-sm font-semibold text-foreground">{row.name}</td>
                <td className="px-4 py-3 text-xs text-slate-500">{row.location}</td>
                <td className="px-4 py-3 text-xs text-slate-600">{row.area}</td>
                <td className="px-4 py-3 text-center font-mono text-sm text-slate-600">{row.total}</td>
                <td className="px-3 py-3 text-center font-mono text-sm font-semibold text-emerald-700">{row.punctual}</td>
                <td className="px-3 py-3 text-center font-mono text-sm font-semibold text-amber-700">{row.tardy}</td>
                <td className="px-3 py-3 text-center font-mono text-sm font-semibold text-red-700">{row.absent}</td>
                <td className="px-5 py-3 text-right font-mono text-sm font-bold text-foreground">{row.rate}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

// ─── Root ─────────────────────────────────────────────────────────────────────

export default function App() {
  const [screen, setScreen] = useState<Screen>("login");

  if (screen === "login") {
    return (
      <LoginScreen
        onLogin={() => setScreen("dashboard")}
        on403={() => setScreen("error403")}
      />
    );
  }

  if (screen === "error403") {
    return <Error403Screen onBack={() => setScreen("dashboard")} />;
  }

  return (
    <div className="flex h-screen overflow-hidden bg-background" style={{ fontFamily: "'Inter', sans-serif" }}>
      <Sidebar active={screen} onChange={setScreen} onLogout={() => setScreen("login")} />
      <div className="flex-1 flex flex-col overflow-hidden min-w-0">
        <TopNavbar active={screen} />
        <main className="flex-1 overflow-y-auto">
          {screen === "dashboard"   && <DashboardScreen />}
          {screen === "master-data" && <MasterDataScreen />}
          {screen === "shifts"      && <ShiftsScreen />}
          {screen === "attendance"  && <AttendanceScreen />}
          {screen === "audit"       && <AuditScreen />}
          {screen === "reports"     && <ReportsScreen />}
        </main>
      </div>
    </div>
  );
}
