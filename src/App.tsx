import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  ArrowLeftRight,
  Battery,
  BatteryCharging,
  Bell,
  BellOff,
  Check,
  ChevronRight,
  Clipboard,
  CloudUpload,
  Copy,
  Download,
  FileArchive,
  FileCode,
  FileImage,
  FileText,
  Folder,
  FolderOpen,
  HardDrive,
  History,
  Laptop,
  Link as LinkIcon,
  Monitor,
  MonitorPlay,
  Music,
  Package,
  Pause,
  PhoneCall,
  Play,
  Plus,
  QrCode,
  Radio,
  RefreshCw,
  RotateCcw,
  Send,
  Share2,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Smartphone,
  Trash2,
  Upload,
  Volume2,
  VolumeX,
  Wifi,
  X,
} from 'lucide-react';

// ============================================================================
// Types & Initial Data
// ============================================================================

type ThemeMode = 'system' | 'light' | 'dark';
type MainScreen = 'device' | 'modules';
type SubTab = 'device' | 'history';

type ModuleId =
  | 'files'
  | 'webshare'
  | 'clipboard'
  | 'notifications'
  | 'media'
  | 'calls'
  | 'storage'
  | 'mirror';

interface DeviceInfo {
  id: string;
  name: string;
  type: 'desktop' | 'laptop' | 'tablet';
  osLabel: string;
  connected: boolean;
  battery: number;
  charging: boolean;
  wifiName: string;
  wifiSpec: string;
  ip: string;
}

interface ModuleConfig {
  id: ModuleId;
  name: string;
  description: string;
  defaultEnabled: boolean;
  accentHex: string;
  cardBgLight: string;
  cardBorderLight: string;
  cardTextLight: string;
  cardBgDark: string;
  cardBorderDark: string;
  cardTextDark: string;
  iconBgLight: string;
  iconBgDark: string;
}

interface TransferItem {
  id: string;
  name: string;
  kind: 'file' | 'folder' | 'apk';
  size: string;
  progress: number;
  status: 'sending' | 'done';
}

interface NotificationItem {
  id: string;
  app: string;
  sender: string;
  text: string;
  time: string;
  replied?: string;
}

interface MediaTrack {
  id: string;
  title: string;
  artist: string;
  album: string;
  duration: string;
  palette: [string, string];
}

interface RemoteNode {
  id: string;
  name: string;
  kind: 'folder' | 'file';
  size?: string;
  modified: string;
  children?: RemoteNode[];
}

interface HistoryEntry {
  id: string;
  type: 'file' | 'clipboard' | 'download' | 'action';
  title: string;
  deviceName: string;
  detail: string;
  time: string;
}

const INITIAL_DEVICES: DeviceInfo[] = [
  {
    id: 'arch-desktop',
    name: 'Desktop Arch GNOME',
    type: 'desktop',
    osLabel: 'Arch Linux · GNOME 47',
    connected: true,
    battery: 100,
    charging: true,
    wifiName: 'Casa_Fiber_6',
    wifiSpec: 'Wi-Fi 6',
    ip: '192.168.1.45',
  },
  {
    id: 'thinkpad-fedora',
    name: 'ThinkPad Fedora',
    type: 'laptop',
    osLabel: 'Fedora 41 Workstation',
    connected: true,
    battery: 78,
    charging: false,
    wifiName: 'Casa_Fiber_6',
    wifiSpec: 'Wi-Fi 6E',
    ip: '192.168.1.82',
  },
  {
    id: 'tablet-android',
    name: 'Tablet Android',
    type: 'tablet',
    osLabel: 'Android 15 · Material You',
    connected: false,
    battery: 42,
    charging: false,
    wifiName: 'Casa_Fiber_6',
    wifiSpec: 'Offline',
    ip: '192.168.1.104',
  },
];

const MODULES_CATALOG: ModuleConfig[] = [
  {
    id: 'files',
    name: 'Transferência de Arquivos',
    description: 'Envie arquivos, pastas ou APKs via LAN sem compressão.',
    defaultEnabled: true,
    accentHex: '#FF6EA0',
    cardBgLight: 'bg-[#FFF0F5]',
    cardBorderLight: 'border-[#FAD4E2]',
    cardTextLight: 'text-[#B82358]',
    cardBgDark: 'dark:bg-[#FF6EA0]/15',
    cardBorderDark: 'dark:border-[#FF6EA0]/25',
    cardTextDark: 'dark:text-[#FFA3C2]',
    iconBgLight: 'bg-[#FF6EA0]',
    iconBgDark: 'dark:bg-[#FF6EA0]',
  },
  {
    id: 'clipboard',
    name: 'Clipboard & Texto Rápido',
    description: 'Sincronize links, notas e códigos copiados em tempo real.',
    defaultEnabled: true,
    accentHex: '#613583',
    cardBgLight: 'bg-[#F2EFFB]',
    cardBorderLight: 'border-[#E0D9F7]',
    cardTextLight: 'text-[#4C3585]',
    cardBgDark: 'dark:bg-[#6366F1]/15',
    cardBorderDark: 'dark:border-[#6366F1]/25',
    cardTextDark: 'dark:text-[#B8BDF9]',
    iconBgLight: 'bg-[#6366F1]',
    iconBgDark: 'dark:bg-[#6366F1]',
  },
  {
    id: 'notifications',
    name: 'Notificações & SMS',
    description: 'Espelhe avisos do sistema e responda mensagens direto do PC.',
    defaultEnabled: true,
    accentHex: '#E66100',
    cardBgLight: 'bg-[#FFF4E8]',
    cardBorderLight: 'border-[#FCE2C4]',
    cardTextLight: 'text-[#B54B00]',
    cardBgDark: 'dark:bg-[#E66100]/15',
    cardBorderDark: 'dark:border-[#E66100]/25',
    cardTextDark: 'dark:text-[#FFBE6F]',
    iconBgLight: 'bg-[#E66100]',
    iconBgDark: 'dark:bg-[#E66100]',
  },
  {
    id: 'media',
    name: 'Controle de Mídia & Volume',
    description: 'Controle músicas, vídeos e o mixer de áudio remoto.',
    defaultEnabled: true,
    accentHex: '#C01C28',
    cardBgLight: 'bg-[#FDEFF5]',
    cardBorderLight: 'border-[#F9D7E6]',
    cardTextLight: 'text-[#A51D58]',
    cardBgDark: 'dark:bg-[#EC4899]/15',
    cardBorderDark: 'dark:border-[#EC4899]/25',
    cardTextDark: 'dark:text-[#F9A8D4]',
    iconBgLight: 'bg-[#D93870]',
    iconBgDark: 'dark:bg-[#D93870]',
  },
  {
    id: 'webshare',
    name: 'Compartilhamento Web / QR',
    description: 'Crie um servidor HTTP local para enviar a qualquer navegador.',
    defaultEnabled: false,
    accentHex: '#0D9488',
    cardBgLight: 'bg-[#EAF9FA]',
    cardBorderLight: 'border-[#C8EEF0]',
    cardTextLight: 'text-[#0E6F78]',
    cardBgDark: 'dark:bg-[#06B6D4]/15',
    cardBorderDark: 'dark:border-[#06B6D4]/25',
    cardTextDark: 'dark:text-[#67E8F9]',
    iconBgLight: 'bg-[#0891B2]',
    iconBgDark: 'dark:bg-[#0891B2]',
  },
  {
    id: 'calls',
    name: 'Chamadas & Localizar Celular',
    description: 'Toque no volume máximo e pause mídia ao atender ligações.',
    defaultEnabled: false,
    accentHex: '#26A269',
    cardBgLight: 'bg-[#EAF9F1]',
    cardBorderLight: 'border-[#C9EEDD]',
    cardTextLight: 'text-[#1D7A4F]',
    cardBgDark: 'dark:bg-[#26A269]/15',
    cardBorderDark: 'dark:border-[#26A269]/25',
    cardTextDark: 'dark:text-[#8FF0A4]',
    iconBgLight: 'bg-[#26A269]',
    iconBgDark: 'dark:bg-[#26A269]',
  },
  {
    id: 'storage',
    name: 'Armazenamento Remoto',
    description: 'Navegue e baixe arquivos da pasta Home via SFTP seguro.',
    defaultEnabled: false,
    accentHex: '#1C71D8',
    cardBgLight: 'bg-[#EDF3F7]',
    cardBorderLight: 'border-[#D4E2EC]',
    cardTextLight: 'text-[#285577]',
    cardBgDark: 'dark:bg-[#38BDF8]/15',
    cardBorderDark: 'dark:border-[#38BDF8]/25',
    cardTextDark: 'dark:text-[#93C5FD]',
    iconBgLight: 'bg-[#2E6B9E]',
    iconBgDark: 'dark:bg-[#2E6B9E]',
  },
  {
    id: 'mirror',
    name: 'Espelhamento de Tela',
    description: 'Transmita a área de trabalho GNOME com baixa latência.',
    defaultEnabled: false,
    accentHex: '#813D9C',
    cardBgLight: 'bg-[#F5EFFA]',
    cardBorderLight: 'border-[#E5D7F3]',
    cardTextLight: 'text-[#6A3084]',
    cardBgDark: 'dark:bg-[#8B5CF6]/15',
    cardBorderDark: 'dark:border-[#8B5CF6]/25',
    cardTextDark: 'dark:text-[#C4B5FD]',
    iconBgLight: 'bg-[#813D9C]',
    iconBgDark: 'dark:bg-[#813D9C]',
  },
];

const INITIAL_TRACKS: MediaTrack[] = [
  {
    id: 'midnight-city',
    title: 'Midnight City',
    artist: 'M83',
    album: "Hurry Up, We're Dreaming",
    duration: '4:03',
    palette: ['#3584E4', '#813D9C'],
  },
  {
    id: 'instant-crush',
    title: 'Instant Crush',
    artist: 'Daft Punk ft. Julian Casablancas',
    album: 'Random Access Memories',
    duration: '5:37',
    palette: ['#E66100', '#C01C28'],
  },
  {
    id: 'nightcall',
    title: 'Nightcall',
    artist: 'Kavinsky',
    album: 'OutRun',
    duration: '4:18',
    palette: ['#1C71D8', '#26A269'],
  },
];

const INITIAL_NOTIFICATIONS: NotificationItem[] = [
  {
    id: 'n1',
    app: 'WhatsApp',
    sender: 'Ana Clara',
    text: 'Conseguiu testar o build novo no Fedora?',
    time: 'Agora',
  },
  {
    id: 'n2',
    app: 'GNOME Software',
    sender: 'Atualizações do Sistema',
    text: '3 pacotes prontos para instalar (Kernel 6.12)',
    time: '12 min',
  },
  {
    id: 'n3',
    app: 'Mensagens SMS',
    sender: 'Banco Digital',
    text: 'Código de verificação: 482-910',
    time: '34 min',
  },
];

const REMOTE_FILESYSTEM: RemoteNode[] = [
  {
    id: 'docs',
    name: 'Documentos',
    kind: 'folder',
    modified: 'Hoje, 14:20',
    children: [
      { id: 'd1', name: 'Arquitetura_ModuDock.pdf', kind: 'file', size: '2,4 MB', modified: 'Hoje, 14:15' },
      { id: 'd2', name: 'Notas_GNOME_47.md', kind: 'file', size: '18 KB', modified: 'Ontem' },
      { id: 'd3', name: 'Orcamento_2026.ods', kind: 'file', size: '412 KB', modified: '22 Nov' },
    ],
  },
  {
    id: 'downloads',
    name: 'Downloads',
    kind: 'folder',
    modified: 'Hoje, 18:05',
    children: [
      { id: 'dl1', name: 'archlinux-2026.11-x86_64.iso', kind: 'file', size: '1,1 GB', modified: 'Hoje, 17:40' },
      { id: 'dl2', name: 'modudock-companion-v1.4.apk', kind: 'file', size: '14,8 MB', modified: 'Hoje, 12:10' },
      { id: 'dl3', name: 'adwaita-wallpapers.tar.gz', kind: 'file', size: '48,2 MB', modified: '19 Nov' },
    ],
  },
  {
    id: 'images',
    name: 'Imagens',
    kind: 'folder',
    modified: 'Ontem',
    children: [
      { id: 'img1', name: 'Captura_Workspace_GNOME.png', kind: 'file', size: '1,9 MB', modified: 'Ontem' },
      { id: 'img2', name: 'Setup_Mesa_2026.jpg', kind: 'file', size: '4,6 MB', modified: '14 Nov' },
    ],
  },
  {
    id: 'projects',
    name: 'Projetos',
    kind: 'folder',
    modified: 'Hoje, 21:10',
    children: [
      { id: 'pr1', name: 'modudock-daemon-rs.zip', kind: 'file', size: '8,3 MB', modified: 'Hoje, 21:08' },
      { id: 'pr2', name: 'libadwaita-theme-tokens.json', kind: 'file', size: '24 KB', modified: 'Hoje, 19:50' },
    ],
  },
];

const INITIAL_HISTORY: HistoryEntry[] = [
  {
    id: 'h1',
    type: 'file',
    title: 'Captura_Workspace_GNOME.png',
    deviceName: 'Desktop Arch GNOME',
    detail: 'Recebido · 1,9 MB',
    time: '23:12',
  },
  {
    id: 'h2',
    type: 'clipboard',
    title: 'https://developer.gnome.org/hig/',
    deviceName: 'ThinkPad Fedora',
    detail: 'Área de transferência sincronizada',
    time: '22:48',
  },
  {
    id: 'h3',
    type: 'download',
    title: 'Arquitetura_ModuDock.pdf',
    deviceName: 'Desktop Arch GNOME',
    detail: 'Baixado via SFTP · 2,4 MB',
    time: '21:30',
  },
];

// ============================================================================
// Reusable GNOME / Adwaita UI Primitives
// ============================================================================

function AdwaitaSwitch({
  checked,
  onChange,
  label,
}: {
  checked: boolean;
  onChange: (next: boolean) => void;
  label?: string;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={(e) => {
        e.stopPropagation();
        onChange(!checked);
      }}
      className={`relative inline-flex h-[28px] w-[48px] shrink-0 cursor-pointer items-center rounded-full p-[3px] transition-colors duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#FF6EA0] ${
        checked
          ? 'bg-[#FF6EA0] dark:bg-[#FF6EA0]'
          : 'bg-[#D5D8DC] dark:bg-[#484848]'
      }`}
    >
      <span
        className={`pointer-events-none inline-block h-[22px] w-[22px] rounded-full bg-white shadow-sm transition-transform duration-200 ease-[cubic-bezier(0.16,1,0.3,1)] ${
          checked ? 'translate-x-[20px]' : 'translate-x-0'
        }`}
      />
    </button>
  );
}

function ModuDockLogo({ className = 'w-8 h-8' }: { className?: string }) {
  return (
    <svg viewBox="0 0 40 40" fill="none" className={className} aria-hidden="true">
      <rect width="40" height="40" rx="12" fill="#FF6EA0" />
      <rect
        x="8"
        y="9"
        width="10.5"
        height="10.5"
        rx="3.2"
        fill="white"
      />
      <rect
        x="21.5"
        y="9"
        width="10.5"
        height="10.5"
        rx="3.2"
        fill="white"
        fillOpacity="0.65"
      />
      <rect
        x="8"
        y="22"
        width="24"
        height="9"
        rx="4.5"
        fill="white"
      />
      <circle cx="13.5" cy="26.5" r="1.75" fill="#FF6EA0" />
      <circle cx="20" cy="26.5" r="1.75" fill="#FF6EA0" />
      <circle cx="26.5" cy="26.5" r="1.75" fill="#FF6EA0" />
    </svg>
  );
}

function DeviceVectorIllustration({
  device,
}: {
  device: DeviceInfo;
}) {
  const dimmedClass = device.connected
    ? 'opacity-100 transition-all duration-300'
    : 'opacity-50 grayscale-[35%] transition-all duration-300';

  if (device.type === 'desktop') {
    return (
      <svg
        viewBox="0 0 240 150"
        fill="none"
        className={`w-[204px] h-[128px] select-none ${dimmedClass}`}
        aria-label="Ilustração Desktop Arch GNOME"
      >
        {/* Stand base */}
        <path
          d="M92 135H148C150.2 135 152 136.8 152 139C152 140.7 150.7 142 149 142H91C89.3 142 88 140.7 88 139C88 136.8 89.8 135 92 135Z"
          className="fill-[#CBD5E1] dark:fill-[#474747]"
        />
        <rect
          x="111"
          y="117"
          width="18"
          height="19"
          rx="2"
          className="fill-[#94A3B8] dark:fill-[#3D3D3D]"
        />
        {/* Outer monitor bezel */}
        <rect
          x="32"
          y="10"
          width="176"
          height="110"
          rx="12"
          className="fill-[#1E242B] dark:fill-[#141414]"
        />
        {/* Screen */}
        <rect
          x="38"
          y="16"
          width="164"
          height="98"
          rx="8"
          fill="url(#gnomeDesktopGrad)"
        />
        {/* GNOME Shell Top Bar */}
        <rect
          x="38"
          y="16"
          width="164"
          height="11"
          rx="3"
          fill="#0F172A"
          fillOpacity="0.65"
        />
        <rect x="44" y="20" width="12" height="3" rx="1.5" fill="white" fillOpacity="0.9" />
        <rect x="110" y="20" width="20" height="3" rx="1.5" fill="white" fillOpacity="0.85" />
        <circle cx="192" cy="21.5" r="1.8" fill="#57E389" />
        {/* Stylized Adwaita Window */}
        <rect
          x="56"
          y="35"
          width="128"
          height="60"
          rx="7"
          className="fill-white/95 dark:fill-[#2B2B2B]/95"
        />
        <rect
          x="56"
          y="35"
          width="128"
          height="12"
          rx="7"
          className="fill-[#F1F5F9] dark:fill-[#363636]"
        />
        <circle cx="175" cy="41" r="2.2" fill="#94A3B8" />
        {/* Arch / GNOME minimalist motif inside window */}
        <rect x="66" y="54" width="38" height="32" rx="5" fill="#FF6EA0" fillOpacity="0.18" />
        <path
          d="M85 61L92 77H78L85 61Z"
          fill="#FF6EA0"
        />
        <rect x="112" y="56" width="60" height="5" rx="2.5" className="fill-[#CBD5E1] dark:fill-[#525252]" />
        <rect x="112" y="66" width="46" height="4" rx="2" className="fill-[#E2E8F0] dark:fill-[#444444]" />
        <rect x="112" y="76" width="32" height="8" rx="4" fill="#FF6EA0" />
        {/* GNOME Dock */}
        <rect
          x="86"
          y="101"
          width="68"
          height="9"
          rx="4.5"
          fill="#0F172A"
          fillOpacity="0.55"
        />
        <circle cx="96" cy="105.5" r="2.5" fill="#FF6EA0" />
        <circle cx="106" cy="105.5" r="2.5" fill="#57E389" />
        <circle cx="116" cy="105.5" r="2.5" fill="#FFBE6F" />
        <circle cx="126" cy="105.5" r="2.5" fill="#F66151" />
        <circle cx="136" cy="105.5" r="2.5" fill="#DC8ADD" />
        <circle cx="145" cy="105.5" r="2.5" fill="white" fillOpacity="0.8" />
        <defs>
          <linearGradient id="gnomeDesktopGrad" x1="38" y1="16" x2="202" y2="114" gradientUnits="userSpaceOnUse">
            <stop stopColor="#FF6EA0" />
            <stop offset="0.55" stopColor="#C84675" />
            <stop offset="1" stopColor="#5C1F38" />
          </linearGradient>
        </defs>
      </svg>
    );
  }

  if (device.type === 'laptop') {
    return (
      <svg
        viewBox="0 0 240 150"
        fill="none"
        className={`w-[204px] h-[128px] select-none ${dimmedClass}`}
        aria-label="Ilustração ThinkPad Fedora"
      >
        {/* Lid */}
        <rect
          x="44"
          y="16"
          width="152"
          height="96"
          rx="10"
          className="fill-[#1E1E1E] dark:fill-[#121212]"
        />
        {/* Screen */}
        <rect
          x="50"
          y="22"
          width="140"
          height="84"
          rx="6"
          fill="url(#fedoraGrad)"
        />
        {/* Top bar */}
        <rect x="50" y="22" width="140" height="9" rx="2" fill="#0F172A" fillOpacity="0.55" />
        <rect x="111" y="25" width="18" height="3" rx="1.5" fill="white" fillOpacity="0.85" />
        {/* Fedora cards */}
        <rect x="64" y="39" width="52" height="52" rx="7" className="fill-white/90 dark:fill-[#2B2B2B]/95" />
        <rect x="124" y="39" width="52" height="24" rx="6" className="fill-white/85 dark:fill-[#2B2B2B]/90" />
        <rect x="124" y="67" width="52" height="24" rx="6" className="fill-white/85 dark:fill-[#2B2B2B]/90" />
        <circle cx="90" cy="60" r="10" fill="#51A2DA" fillOpacity="0.25" />
        <path d="M87 60C87 57.8 88.8 56 91 56H94V59H91C90.4 59 90 59.4 90 60V64H87V60Z" fill="#3C6EB4" />
        {/* Base Deck */}
        <path
          d="M22 114H218L226 127C227 129.5 225.2 132 222.5 132H17.5C14.8 132 13 129.5 14 127L22 114Z"
          className="fill-[#33363B] dark:fill-[#242424]"
        />
        {/* ThinkPad Red TrackPoint & Touchpad */}
        <circle cx="120" cy="119" r="2.2" fill="#E01B24" />
        <rect x="98" y="123" width="44" height="6" rx="2" className="fill-[#4B5058] dark:fill-[#333333]" />
        <defs>
          <linearGradient id="fedoraGrad" x1="50" y1="22" x2="190" y2="106" gradientUnits="userSpaceOnUse">
            <stop stopColor="#3C6EB4" />
            <stop offset="1" stopColor="#294172" />
          </linearGradient>
        </defs>
      </svg>
    );
  }

  return (
    <svg
      viewBox="0 0 240 150"
      fill="none"
      className={`w-[204px] h-[128px] select-none ${dimmedClass}`}
      aria-label="Ilustração Tablet Android"
    >
      <rect
        x="42"
        y="16"
        width="156"
        height="116"
        rx="16"
        className="fill-[#252A30] dark:fill-[#141414]"
      />
      <rect
        x="49"
        y="23"
        width="142"
        height="102"
        rx="11"
        fill="url(#tabletGrad)"
      />
      <circle cx="120" cy="19.5" r="1.5" fill="#64748B" />
      {/* Modular tiles on tablet */}
      <rect x="60" y="36" width="56" height="44" rx="8" fill="white" fillOpacity="0.92" />
      <rect x="124" y="36" width="56" height="44" rx="8" fill="white" fillOpacity="0.82" />
      <rect x="60" y="88" width="120" height="24" rx="7" fill="white" fillOpacity="0.78" />
      <circle cx="75" cy="52" r="7" fill="#26A269" fillOpacity="0.25" />
      <circle cx="139" cy="52" r="7" fill="#FF6EA0" fillOpacity="0.3" />
      <rect x="96" y="119" width="48" height="2.5" rx="1.25" fill="white" fillOpacity="0.65" />
      <defs>
        <linearGradient id="tabletGrad" x1="49" y1="23" x2="191" y2="125" gradientUnits="userSpaceOnUse">
          <stop stopColor="#FF6EA0" />
          <stop offset="1" stopColor="#A63462" />
        </linearGradient>
      </defs>
    </svg>
  );
}

function StylizedQRCode({ active = true }: { active?: boolean }) {
  // Clean deterministic 11x11 QR matrix for crisp UI rendering
  const matrix = [
    [1, 1, 1, 0, 1, 0, 1, 0, 1, 1, 1],
    [1, 0, 1, 0, 0, 1, 0, 0, 1, 0, 1],
    [1, 1, 1, 0, 1, 1, 1, 0, 1, 1, 1],
    [0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0],
    [1, 0, 1, 1, 0, 1, 1, 0, 1, 0, 1],
    [0, 1, 0, 1, 1, 0, 1, 1, 0, 1, 0],
    [1, 1, 0, 0, 1, 1, 0, 1, 1, 0, 1],
    [0, 0, 0, 0, 1, 0, 1, 0, 0, 1, 0],
    [1, 1, 1, 0, 0, 1, 1, 0, 1, 1, 0],
    [1, 0, 1, 0, 1, 0, 0, 1, 0, 0, 1],
    [1, 1, 1, 0, 1, 1, 0, 0, 1, 0, 1],
  ];

  return (
    <div
      className={`inline-flex items-center justify-center rounded-2xl bg-white p-3.5 shadow-sm border border-slate-200 transition-opacity duration-200 ${
        active ? 'opacity-100' : 'opacity-35 grayscale'
      }`}
    >
      <div className="grid grid-cols-11 gap-1">
        {matrix.flatMap((row, rIdx) =>
          row.map((cell, cIdx) => (
            <span
              key={`${rIdx}-${cIdx}`}
              className={`h-2.5 w-2.5 rounded-[2px] ${
                cell ? 'bg-[#1E1E1E]' : 'bg-transparent'
              }`}
            />
          ))
        )}
      </div>
    </div>
  );
}

function ModuleCornerIcon({ id, className }: { id: ModuleId; className: string }) {
  switch (id) {
    case 'files':
      return <FolderOpen className={className} strokeWidth={1.6} />;
    case 'webshare':
      return <QrCode className={className} strokeWidth={1.6} />;
    case 'clipboard':
      return <Clipboard className={className} strokeWidth={1.6} />;
    case 'notifications':
      return <Bell className={className} strokeWidth={1.6} />;
    case 'media':
      return <Music className={className} strokeWidth={1.6} />;
    case 'calls':
      return <PhoneCall className={className} strokeWidth={1.6} />;
    case 'storage':
      return <HardDrive className={className} strokeWidth={1.6} />;
    case 'mirror':
      return <MonitorPlay className={className} strokeWidth={1.6} />;
  }
}

function ModuleBadgeIcon({ id }: { id: ModuleId }) {
  const cls = 'w-4 h-4 text-white';
  switch (id) {
    case 'files':
      return <Folder className={cls} />;
    case 'webshare':
      return <QrCode className={cls} />;
    case 'clipboard':
      return <Clipboard className={cls} />;
    case 'notifications':
      return <Bell className={cls} />;
    case 'media':
      return <Music className={cls} />;
    case 'calls':
      return <PhoneCall className={cls} />;
    case 'storage':
      return <HardDrive className={cls} />;
    case 'mirror':
      return <MonitorPlay className={cls} />;
  }
}

function SwipeableBottomSheet({
  onClose,
  maxHeightClass = 'max-h-[85%]',
  children,
}: {
  onClose: () => void;
  maxHeightClass?: string;
  children: React.ReactNode;
}) {
  const [dragY, setDragY] = useState(0);
  const [isDragging, setIsDragging] = useState(false);
  const didSwipeRef = useRef(false);
  const dragStateRef = useRef<{
    active: boolean;
    locked: boolean;
    startX: number;
    startY: number;
    startTime: number;
    scrollEl: HTMLElement | null;
  }>({
    active: false,
    locked: false,
    startX: 0,
    startY: 0,
    startTime: 0,
    scrollEl: null,
  });

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    const target = e.target as HTMLElement | null;
    if (!target) return;
    const tag = target.tagName;
    if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || target.closest('[role="switch"]')) {
      return;
    }

    const scrollEl = target.closest('[data-sheet-scroll]') as HTMLElement | null;
    dragStateRef.current = {
      active: true,
      locked: false,
      startX: e.clientX,
      startY: e.clientY,
      startTime: Date.now(),
      scrollEl,
    };
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const st = dragStateRef.current;
    if (!st.active) return;

    const dx = e.clientX - st.startX;
    const dy = e.clientY - st.startY;

    if (!st.locked) {
      if (Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy)) {
        st.active = false;
        return;
      }
      if (dy > 8) {
        if (st.scrollEl && st.scrollEl.scrollTop > 2) {
          st.active = false;
          return;
        }
        st.locked = true;
        setIsDragging(true);
      } else if (dy < -10) {
        st.active = false;
        return;
      }
    }

    if (st.locked) {
      setDragY(Math.max(0, dy));
    }
  };

  const finishDrag = (e: React.PointerEvent<HTMLDivElement>) => {
    const st = dragStateRef.current;
    if (!st.active) return;

    const dy = e.clientY - st.startY;
    const elapsed = Math.max(1, Date.now() - st.startTime);
    const velocity = dy / elapsed;

    const wasLocked = st.locked;
    st.active = false;
    st.locked = false;

    if (wasLocked) {
      didSwipeRef.current = true;
      window.requestAnimationFrame(() => {
        didSwipeRef.current = false;
      });

      if (dy > 80 || (velocity > 0.42 && dy > 24)) {
        onClose();
        return;
      }
    }

    setIsDragging(false);
    setDragY(0);
  };

  const backdropOpacity = Math.max(0.1, 1 - dragY / 320);

  return (
    <div
      className="fixed inset-0 z-50 flex flex-col justify-end bg-black/45 backdrop-blur-[2px] transition-opacity duration-200"
      style={{ opacity: backdropOpacity }}
      onClick={onClose}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        onClickCapture={(e) => {
          if (didSwipeRef.current) {
            e.stopPropagation();
            e.preventDefault();
          }
        }}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={finishDrag}
        onPointerCancel={finishDrag}
        style={{ transform: `translateY(${dragY}px)` }}
        className={`w-full sm:max-w-xl sm:mx-auto ${maxHeightClass} rounded-t-[28px] bg-[#FAFAFA] dark:bg-[#262626] border-t sm:border-x border-[#E2E8F0] dark:border-[#3A3A3A] shadow-2xl flex flex-col overflow-hidden pb-[env(safe-area-inset-bottom,0px)] ${
          isDragging
            ? 'transition-none select-none'
            : 'transition-transform duration-200 ease-[cubic-bezier(0.16,1,0.3,1)]'
        }`}
      >
        {/* Drag Handle */}
        <div className="pt-3 pb-1 flex justify-center shrink-0 touch-none cursor-grab active:cursor-grabbing">
          <div className="h-1.5 w-10 rounded-full bg-[#CBD5E1] dark:bg-[#4B4B4B]" />
        </div>
        {children}
      </div>
    </div>
  );
}

// ============================================================================
// Main Application
// ============================================================================

export default function App() {
  // Theme state: 'system' | 'light' | 'dark'
  const [themeMode, setThemeMode] = useState<ThemeMode>('light');
  const [systemPrefersDark, setSystemPrefersDark] = useState<boolean>(() => {
    if (typeof window !== 'undefined' && window.matchMedia) {
      return window.matchMedia('(prefers-color-scheme: dark)').matches;
    }
    return false;
  });

  useEffect(() => {
    if (typeof window === 'undefined' || !window.matchMedia) return;
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    const handler = (e: MediaQueryListEvent) => setSystemPrefersDark(e.matches);
    mq.addEventListener('change', handler);
    return () => mq.removeEventListener('change', handler);
  }, []);

  const isDark = themeMode === 'dark' || (themeMode === 'system' && systemPrefersDark);

  useEffect(() => {
    const root = document.documentElement;
    if (isDark) {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
  }, [isDark]);

  // Navigation & Device State
  const [mainScreen, setMainScreen] = useState<MainScreen>('device');
  const [subTab, setSubTab] = useState<SubTab>('device');
  const [devices, setDevices] = useState<DeviceInfo[]>(INITIAL_DEVICES);
  const [activeDeviceIndex, setActiveDeviceIndex] = useState<number>(0);
  const activeDevice = devices[activeDeviceIndex] ?? devices[0];

  // Enabled Modules (4 active by default -> 2x2 grid)
  const [enabledModules, setEnabledModules] = useState<Record<ModuleId, boolean>>({
    files: true,
    clipboard: true,
    notifications: true,
    media: true,
    webshare: false,
    calls: false,
    storage: false,
    mirror: false,
  });

  // Modals / Bottom Sheets
  const [activeSheet, setActiveSheet] = useState<ModuleId | null>(null);
  const [showPairModal, setShowPairModal] = useState(false);
  const [showQuickSendModal, setShowQuickSendModal] = useState(false);
  const [showDevicePicker, setShowDevicePicker] = useState(false);

  // Horizontal Swipe Gesture State for Main Area Tabs (Dispositivo <-> Histórico <-> Módulos)
  const [tabDragX, setTabDragX] = useState(0);
  const [isSwipingTabs, setIsSwipingTabs] = useState(false);
  const didSwipeMainRef = useRef(false);
  const mainSwipeRef = useRef<{
    active: boolean;
    locked: boolean;
    startX: number;
    startY: number;
    startTime: number;
  }>({
    active: false,
    locked: false,
    startX: 0,
    startY: 0,
    startTime: 0,
  });

  const currentTabIndex = mainScreen === 'modules' ? 2 : subTab === 'history' ? 1 : 0;

  const goToTabIndex = (index: number) => {
    const clamped = Math.max(0, Math.min(2, index));
    if (clamped === 0) {
      setMainScreen('device');
      setSubTab('device');
    } else if (clamped === 1) {
      setMainScreen('device');
      setSubTab('history');
    } else {
      setMainScreen('modules');
    }
  };

  const handleMainPointerDown = (e: React.PointerEvent<HTMLElement>) => {
    const target = e.target as HTMLElement | null;
    if (!target) return;
    const tag = target.tagName;
    if (
      tag === 'INPUT' ||
      tag === 'TEXTAREA' ||
      tag === 'SELECT' ||
      target.closest('[role="switch"]') ||
      target.closest('[data-no-swipe]')
    ) {
      return;
    }

    mainSwipeRef.current = {
      active: true,
      locked: false,
      startX: e.clientX,
      startY: e.clientY,
      startTime: Date.now(),
    };
  };

  const handleMainPointerMove = (e: React.PointerEvent<HTMLElement>) => {
    const st = mainSwipeRef.current;
    if (!st.active) return;

    const dx = e.clientX - st.startX;
    const dy = e.clientY - st.startY;

    if (!st.locked) {
      if (Math.abs(dy) > 12 && Math.abs(dy) > Math.abs(dx)) {
        st.active = false;
        return;
      }
      if (Math.abs(dx) > 12 && Math.abs(dx) > Math.abs(dy) * 1.2) {
        st.locked = true;
        setIsSwipingTabs(true);
      }
    }

    if (st.locked) {
      const atLeftEdge = currentTabIndex === 0 && dx > 0;
      const atRightEdge = currentTabIndex === 2 && dx < 0;
      if (atLeftEdge || atRightEdge) {
        setTabDragX(Math.max(-24, Math.min(24, dx * 0.18)));
      } else {
        setTabDragX(Math.max(-68, Math.min(68, dx * 0.45)));
      }
    }
  };

  const finishMainSwipe = (e: React.PointerEvent<HTMLElement>) => {
    const st = mainSwipeRef.current;
    if (!st.active) return;

    const dx = e.clientX - st.startX;
    const elapsed = Math.max(1, Date.now() - st.startTime);
    const velocityX = Math.abs(dx) / elapsed;

    const wasLocked = st.locked;
    st.active = false;
    st.locked = false;

    if (wasLocked) {
      didSwipeMainRef.current = true;
      window.requestAnimationFrame(() => {
        didSwipeMainRef.current = false;
      });

      if (Math.abs(dx) > 52 || (velocityX > 0.38 && Math.abs(dx) > 24)) {
        if (dx < 0 && currentTabIndex < 2) {
          goToTabIndex(currentTabIndex + 1);
        } else if (dx > 0 && currentTabIndex > 0) {
          goToTabIndex(currentTabIndex - 1);
        }
      }
    }

    setIsSwipingTabs(false);
    setTabDragX(0);
  };

  // Toast banner inside mobile screen
  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  const showToast = (msg: string) => {
    setToastMsg(msg);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToastMsg(null), 2600);
  };

  // History log
  const [history, setHistory] = useState<HistoryEntry[]>(INITIAL_HISTORY);
  const [historyFilter, setHistoryFilter] = useState<'all' | 'file' | 'clipboard'>('all');

  const addHistory = (
    type: HistoryEntry['type'],
    title: string,
    detail: string,
    deviceName = activeDevice.name
  ) => {
    const now = new Date();
    const time = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
    setHistory((prev) => [
      {
        id: `h-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
        type,
        title,
        deviceName,
        detail,
        time,
      },
      ...prev,
    ]);
  };

  // --------------------------------------------------------------------------
  // Module 1: File Transfer State
  // --------------------------------------------------------------------------
  const [autoAcceptFiles, setAutoAcceptFiles] = useState(true);
  const [transferQueue, setTransferQueue] = useState<TransferItem[]>([
    {
      id: 't1',
      name: 'Relatorio_GNOME_Design.pdf',
      kind: 'file',
      size: '3,8 MB',
      progress: 100,
      status: 'done',
    },
  ]);

  const enqueueSimulatedTransfer = (name: string, kind: TransferItem['kind'], size: string) => {
    const id = `tr-${Date.now()}-${Math.random().toString(36).slice(2, 5)}`;
    setTransferQueue((prev) => [{ id, name, kind, size, progress: 8, status: 'sending' }, ...prev]);

    let current = 8;
    const interval = window.setInterval(() => {
      current = Math.min(100, current + Math.floor(Math.random() * 24 + 14));
      setTransferQueue((prev) =>
        prev.map((item) =>
          item.id === id
            ? { ...item, progress: current, status: current >= 100 ? 'done' : 'sending' }
            : item
        )
      );
      if (current >= 100) {
        window.clearInterval(interval);
        addHistory('file', name, `Enviado · ${size}`);
        showToast(`${name} enviado para ${activeDevice.name}`);
      }
    }, 240);
  };

  // --------------------------------------------------------------------------
  // Module 2: Web / QR Share State
  // --------------------------------------------------------------------------
  const [webServerOn, setWebServerOn] = useState(true);
  const [copiedUrl, setCopiedUrl] = useState(false);

  // --------------------------------------------------------------------------
  // Module 3: Clipboard & Quick Text State
  // --------------------------------------------------------------------------
  const [clipboardText, setClipboardText] = useState(
    'flatpak install flathub org.gnome.Builder'
  );
  const [clipboardHistory, setClipboardHistory] = useState<string[]>([
    'flatpak install flathub org.gnome.Builder',
    'https://developer.gnome.org/hig/',
    'sudo pacman -Syu --noconfirm',
  ]);
  const [clipboardDraft, setClipboardDraft] = useState('');
  const [copiedClip, setCopiedClip] = useState(false);

  const handleCopyText = (text: string, onDone?: () => void) => {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).catch(() => {});
    }
    onDone?.();
  };

  const handlePushClipboard = () => {
    const trimmed = clipboardDraft.trim();
    if (!trimmed) return;
    setClipboardText(trimmed);
    setClipboardHistory((prev) => [trimmed, ...prev.filter((i) => i !== trimmed)].slice(0, 3));
    setClipboardDraft('');
    addHistory('clipboard', trimmed, 'Texto enviado para área compartilhada');
    showToast(`Texto sincronizado com ${activeDevice.name}`);
  };

  // --------------------------------------------------------------------------
  // Module 4: Notifications & SMS State
  // --------------------------------------------------------------------------
  const [notifications, setNotifications] = useState<NotificationItem[]>(INITIAL_NOTIFICATIONS);
  const [replyDrafts, setReplyDrafts] = useState<Record<string, string>>({});

  const handleReplyNotification = (id: string) => {
    const reply = (replyDrafts[id] || '').trim();
    if (!reply) return;
    setNotifications((prev) =>
      prev.map((n) => (n.id === id ? { ...n, replied: reply } : n))
    );
    setReplyDrafts((prev) => ({ ...prev, [id]: '' }));
    addHistory('action', `Resposta rápida`, `"${reply}" enviada`);
    showToast('Resposta enviada');
  };

  // --------------------------------------------------------------------------
  // Module 5: Media & Volume State
  // --------------------------------------------------------------------------
  const [trackIdx, setTrackIdx] = useState(0);
  const [isPlaying, setIsPlaying] = useState(true);
  const [pcVolume, setPcVolume] = useState(64);
  const [isMuted, setIsMuted] = useState(false);
  const currentTrack = INITIAL_TRACKS[trackIdx];

  // --------------------------------------------------------------------------
  // Module 6: Calls & Find Phone State
  // --------------------------------------------------------------------------
  const [isRinging, setIsRinging] = useState(false);
  const [pauseMediaOnCall, setPauseMediaOnCall] = useState(true);

  // --------------------------------------------------------------------------
  // Module 7: Remote Storage State
  // --------------------------------------------------------------------------
  const [currentFolderId, setCurrentFolderId] = useState<string | null>(null);
  const [downloadingFileId, setDownloadingFileId] = useState<string | null>(null);

  const activeFolder = useMemo(
    () => REMOTE_FILESYSTEM.find((f) => f.id === currentFolderId) ?? null,
    [currentFolderId]
  );

  const handleDownloadRemoteFile = (file: RemoteNode) => {
    setDownloadingFileId(file.id);
    window.setTimeout(() => {
      setDownloadingFileId(null);
      addHistory('download', file.name, `Baixado via SFTP · ${file.size ?? '—'}`);
      showToast(`${file.name} salvo em Downloads`);
    }, 900);
  };

  // --------------------------------------------------------------------------
  // Module 8: Screen Mirroring State
  // --------------------------------------------------------------------------
  const [mirrorQuality, setMirrorQuality] = useState<'1080p' | '720p'>('1080p');
  const [mirrorScope, setMirrorScope] = useState<'full' | 'window'>('full');
  const [isMirroring, setIsMirroring] = useState(false);

  // --------------------------------------------------------------------------
  // Quick Send & Pair Modals State
  // --------------------------------------------------------------------------
  const [quickSendTab, setQuickSendTab] = useState<'text' | 'file'>('text');
  const [quickSendText, setQuickSendText] = useState('');
  const [pairingDevices, setPairingDevices] = useState([
    { id: 'ubuntu-ws', name: 'Workstation Ubuntu 24.04', ip: '192.168.1.63', paired: false },
    { id: 'steam-deck', name: 'Steam Deck (SteamOS)', ip: '192.168.1.91', paired: false },
  ]);

  // --------------------------------------------------------------------------
  // Helpers
  // --------------------------------------------------------------------------
  const enabledCatalog = useMemo(
    () => MODULES_CATALOG.filter((m) => enabledModules[m.id]),
    [enabledModules]
  );

  const cycleDevice = () => {
    const nextIdx = (activeDeviceIndex + 1) % devices.length;
    setActiveDeviceIndex(nextIdx);
    showToast(`Alternado para ${devices[nextIdx].name}`);
  };

  const toggleDeviceConnection = (id: string) => {
    setDevices((prev) =>
      prev.map((d) =>
        d.id === id
          ? {
              ...d,
              connected: !d.connected,
              wifiSpec: !d.connected ? 'Wi-Fi 6' : 'Offline',
            }
          : d
      )
    );
  };

  const getModuleSubtitle = (id: ModuleId): string => {
    switch (id) {
      case 'files': {
        const sendingCount = transferQueue.filter((t) => t.status === 'sending').length;
        return sendingCount > 0 ? `Enviando ${sendingCount} item(ns)...` : 'Pronto para enviar';
      }
      case 'webshare':
        return webServerOn ? 'Servidor local ativo' : 'Servidor local off';
      case 'clipboard':
        return clipboardText.length > 22
          ? `${clipboardText.slice(0, 22)}...`
          : clipboardText;
      case 'notifications':
        return notifications.length === 0
          ? 'Nenhuma notificação'
          : `${notifications.length} ${notifications.length === 1 ? 'nova notificação' : 'novas notificações'}`;
      case 'media':
        return isPlaying
          ? `Tocando: ${currentTrack.title}`
          : `Pausado: ${currentTrack.title}`;
      case 'calls':
        return isRinging ? 'Tocando no máximo!' : 'Toque remoto ativo';
      case 'storage':
        return 'SFTP / Pasta Home';
      case 'mirror':
        return isMirroring ? 'Transmitindo agora' : 'Baixa latência (60fps)';
    }
  };

  const handleResetModules = () => {
    setEnabledModules({
      files: true,
      clipboard: true,
      notifications: true,
      media: true,
      webshare: false,
      calls: false,
      storage: false,
      mirror: false,
    });
    showToast('Módulos padrão restaurados (4 ativos)');
  };

  const handlePairNewDevice = (dev: { id: string; name: string; ip: string }) => {
    setPairingDevices((prev) =>
      prev.map((d) => (d.id === dev.id ? { ...d, paired: true } : d))
    );
    const exists = devices.some((d) => d.id === dev.id);
    if (!exists) {
      const newDev: DeviceInfo = {
        id: dev.id,
        name: dev.name,
        type: 'laptop',
        osLabel: 'Linux · GNOME Shell',
        connected: true,
        battery: 94,
        charging: true,
        wifiName: 'Casa_Fiber_6',
        wifiSpec: 'Wi-Fi 6',
        ip: dev.ip,
      };
      setDevices((prev) => [...prev, newDev]);
      setActiveDeviceIndex(devices.length);
    }
    setShowPairModal(false);
    showToast(`${dev.name} pareado e conectado`);
  };

  const filteredHistory = useMemo(() => {
    if (historyFilter === 'all') return history;
    if (historyFilter === 'file') return history.filter((h) => h.type === 'file' || h.type === 'download');
    return history.filter((h) => h.type === 'clipboard');
  }, [history, historyFilter]);

  const activeModuleMeta = activeSheet
    ? MODULES_CATALOG.find((m) => m.id === activeSheet) ?? null
    : null;

  // ==========================================================================
  // Render
  // ==========================================================================
  return (
    <div className="relative w-full min-h-screen bg-[#FAFAFA] dark:bg-[#1E1E1E] text-[#1E1E1E] dark:text-[#F3F4F6] flex flex-col overflow-x-hidden pl-[env(safe-area-inset-left,0px)] pr-[env(safe-area-inset-right,0px)] transition-colors duration-300">
      {/* Subtle GNOME Top Ambient Gradient (Soft Rose Tint in Light Mode, Deep Plum-Charcoal in Dark Mode) */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-x-0 top-0 h-64 bg-gradient-to-b from-[#FCECF2] via-[#FFF6F9]/60 to-transparent dark:from-[#36222B]/55 dark:via-[#1E1E1E]/20 dark:to-transparent transition-colors duration-300"
      />

      {/* App Header Bar (Logo Left, Pair Button Right) */}
      <header className="relative z-20 flex items-center justify-between px-5 sm:px-8 pt-[calc(env(safe-area-inset-top,0px)+14px)] pb-2 shrink-0 w-full">
        <div className="flex items-center gap-2.5 min-w-0">
          <ModuDockLogo className="w-8 h-8 shrink-0 shadow-xs" />
          <span className="text-[20px] font-bold tracking-tight text-[#1E1E1E] dark:text-[#F3F4F6] whitespace-nowrap">
            ModuDock
          </span>
        </div>

        <button
          type="button"
          onClick={() => setShowPairModal(true)}
          aria-label="Parear novo dispositivo"
          className="min-h-[44px] min-w-[44px] inline-flex items-center justify-center rounded-full bg-white/80 dark:bg-[#2A2A2A] border border-[#E2E8F0] dark:border-[#3A3A3A] text-[#1E1E1E] dark:text-[#F3F4F6] hover:bg-[#FFF0F5] dark:hover:bg-[#353535] active:scale-95 transition-all duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#FF6EA0]"
        >
          <div className="relative flex items-center justify-center">
            <QrCode className="w-[19px] h-[19px]" strokeWidth={2} />
            <Plus
              className="w-3 h-3 absolute -top-1.5 -right-1.5 bg-[#FF6EA0] text-white rounded-full p-[1px]"
              strokeWidth={3}
            />
          </div>
        </button>
      </header>

      {/* Scrollable Content Area (Supports horizontal swipe between tabs) */}
      <main
        onPointerDown={handleMainPointerDown}
        onPointerMove={handleMainPointerMove}
        onPointerUp={finishMainSwipe}
        onPointerCancel={finishMainSwipe}
        onClickCapture={(e) => {
          if (didSwipeMainRef.current) {
            e.stopPropagation();
            e.preventDefault();
          }
        }}
        style={{ paddingBottom: 'calc(7rem + env(safe-area-inset-bottom, 0px))' }}
        className={`relative z-10 flex-1 w-full overflow-x-hidden px-5 sm:px-8 pb-28 touch-pan-y ${
          isSwipingTabs ? 'select-none' : ''
        }`}
      >
          <div
            style={{ transform: `translateX(${tabDragX}px)` }}
            className={
              isSwipingTabs
                ? 'transition-none'
                : 'transition-transform duration-200 ease-[cubic-bezier(0.16,1,0.3,1)]'
            }
          >
          {mainScreen === 'device' ? (
            <>
              {/* Sub-navigation & Quick Switch Row (Matching "Device | Games" + "⇄") */}
              <div className="flex items-center justify-between pt-2 pb-3.5">
                <div className="flex items-baseline gap-5">
                  <button
                    type="button"
                    onClick={() => setSubTab('device')}
                    className={`min-h-[40px] px-0.5 text-left transition-all duration-200 whitespace-nowrap ${
                      subTab === 'device'
                        ? 'text-[21px] font-bold text-[#1E1E1E] dark:text-[#F3F4F6]'
                        : 'text-[16px] font-medium text-[#7B818C] dark:text-[#9CA3AF] hover:text-[#1E1E1E] dark:hover:text-white'
                    }`}
                  >
                    Dispositivo
                  </button>
                  <button
                    type="button"
                    onClick={() => setSubTab('history')}
                    className={`min-h-[40px] px-0.5 text-left transition-all duration-200 whitespace-nowrap ${
                      subTab === 'history'
                        ? 'text-[21px] font-bold text-[#1E1E1E] dark:text-[#F3F4F6]'
                        : 'text-[16px] font-medium text-[#7B818C] dark:text-[#9CA3AF] hover:text-[#1E1E1E] dark:hover:text-white'
                    }`}
                  >
                    Histórico
                  </button>
                </div>

                <button
                  type="button"
                  onClick={cycleDevice}
                  title="Alternar dispositivo rapidamente"
                  aria-label="Alternar dispositivo rapidamente"
                  className="min-h-[44px] min-w-[44px] inline-flex items-center justify-center rounded-full text-[#1E1E1E] dark:text-[#F3F4F6] hover:bg-black/5 dark:hover:bg-white/10 active:scale-90 transition-all duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#FF6EA0]"
                >
                  <ArrowLeftRight className="w-[20px] h-[20px]" strokeWidth={2} />
                </button>
              </div>

              {subTab === 'device' ? (
                <div className="space-y-3.5">
                  {/* HERO CARD */}
                  <section
                    aria-label="Dispositivo selecionado"
                    className="rounded-3xl bg-white dark:bg-[#2A2A2A] border border-[#E2E8F0] dark:border-[#3A3A3A] p-4.5 transition-colors duration-300"
                  >
                    {/* Top row inside Hero Card */}
                    <div className="flex items-center justify-between gap-2">
                      <div className="min-w-0">
                        <h1 className="text-[16px] font-semibold tracking-tight text-[#1E1E1E] dark:text-[#F3F4F6] truncate">
                          {activeDevice.name}
                        </h1>
                      </div>

                      <button
                        type="button"
                        onClick={() => setShowDevicePicker(true)}
                        className="inline-flex items-center gap-1.5 min-h-[36px] pl-2 pr-1 rounded-full hover:bg-slate-100 dark:hover:bg-[#353535] transition-colors shrink-0"
                        aria-label="Selecionar ou gerenciar dispositivo"
                      >
                        <span
                          className={`inline-block w-2 h-2 rounded-full ${
                            activeDevice.connected
                              ? 'bg-[#26A269] dark:bg-[#57E389]'
                              : 'bg-[#94A3B8] dark:bg-[#6B7280]'
                          }`}
                        />
                        <span
                          className={`text-[12.5px] font-medium whitespace-nowrap ${
                            activeDevice.connected
                              ? 'text-[#1D7A4F] dark:text-[#8FF0A4]'
                              : 'text-[#64748B] dark:text-[#9CA3AF]'
                          }`}
                        >
                          {activeDevice.connected ? 'Conectado' : 'Desconectado'}
                        </span>
                        <span className="inline-flex h-6 w-6 items-center justify-center rounded-full bg-[#F1F5F9] dark:bg-[#383838] text-[#475569] dark:text-[#D1D5DB]">
                          <ChevronRight className="w-3.5 h-3.5" strokeWidth={2.4} />
                        </span>
                      </button>
                    </div>

                    {/* Center Device Illustration */}
                    <div className="flex items-center justify-center py-4">
                      <DeviceVectorIllustration device={activeDevice} />
                    </div>

                    {/* Bottom Compact Indicators */}
                    <div className="flex items-center justify-between gap-2 pt-2 border-t border-[#F1F5F9] dark:border-[#363636] text-[12px] text-[#5E6573] dark:text-[#A3AAB5]">
                      <div className="flex items-center gap-1.5 tabular-nums">
                        {activeDevice.charging ? (
                          <BatteryCharging className="w-3.5 h-3.5 text-[#26A269] dark:text-[#57E389]" />
                        ) : (
                          <Battery className="w-3.5 h-3.5" />
                        )}
                        <span className="font-medium">
                          {activeDevice.battery}%{activeDevice.charging ? ' AC' : ''}
                        </span>
                      </div>

                      <span aria-hidden="true" className="opacity-40">·</span>

                      <div className="flex items-center gap-1.5 min-w-0">
                        <Wifi className="w-3.5 h-3.5 shrink-0 text-[#FF6EA0]" />
                        <span className="truncate font-medium">{activeDevice.wifiName}</span>
                      </div>

                      <span aria-hidden="true" className="opacity-40">·</span>

                      <span className="font-mono text-[11.5px] tabular-nums shrink-0">
                        {activeDevice.ip}
                      </span>
                    </div>
                  </section>

                  {/* QUICK BAR (Matching "Connect Peripheral" + "Connect Now" pill) */}
                  <section
                    aria-label="Ação rápida de transferência"
                    className="rounded-2xl bg-white dark:bg-[#2A2A2A] border border-[#E2E8F0] dark:border-[#3A3A3A] px-4 py-3 flex items-center justify-between gap-3 transition-colors duration-300"
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      <div className="h-9 w-9 rounded-xl bg-[#FFF0F5] dark:bg-[#FF6EA0]/20 text-[#D93870] dark:text-[#FF8BB3] flex items-center justify-center shrink-0">
                        <Share2 className="w-[18px] h-[18px]" strokeWidth={2} />
                      </div>
                      <span className="text-[14px] font-medium text-[#1E1E1E] dark:text-[#F3F4F6] truncate">
                        Transferência Direta
                      </span>
                    </div>

                    <button
                      type="button"
                      onClick={() => setShowQuickSendModal(true)}
                      className="min-h-[38px] px-4 py-1.5 rounded-full border border-[#FF6EA0] text-[#D93870] dark:text-[#FF8BB3] hover:bg-[#FF6EA0] hover:text-white dark:hover:bg-[#FF6EA0] dark:hover:text-[#111827] text-[12.5px] font-semibold whitespace-nowrap shrink-0 active:scale-95 transition-all duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#FF6EA0]"
                    >
                      Enviar Agora
                    </button>
                  </section>

                  {/* DYNAMIC MODULAR GRID (2 Columns, only enabled modules) */}
                  {enabledCatalog.length > 0 ? (
                    <section aria-label="Módulos ativos" className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-4 gap-3 pt-0.5">
                      {enabledCatalog.map((mod) => (
                        <button
                          key={mod.id}
                          type="button"
                          onClick={() => setActiveSheet(mod.id)}
                          className={`group relative overflow-hidden rounded-2xl border p-3.5 h-[106px] text-left flex flex-col justify-between active:scale-[0.98] transition-all duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#FF6EA0] ${mod.cardBgLight} ${mod.cardBorderLight} ${mod.cardBgDark} ${mod.cardBorderDark}`}
                        >
                          <div className="relative z-10 pr-4">
                            <h2
                              className={`text-[14px] font-semibold leading-snug tracking-tight ${mod.cardTextLight} ${mod.cardTextDark}`}
                            >
                              {mod.name}
                            </h2>
                            <p className="mt-1 text-[11.5px] font-medium text-[#475569]/85 dark:text-[#D1D5DB]/75 truncate">
                              {getModuleSubtitle(mod.id)}
                            </p>
                          </div>

                          {/* Large semi-transparent corner icon subtly cropped by card edge */}
                          <div
                            aria-hidden="true"
                            className={`pointer-events-none absolute -right-2 -bottom-2.5 transition-transform duration-300 group-hover:scale-105 ${mod.cardTextLight} ${mod.cardTextDark}`}
                          >
                            <ModuleCornerIcon
                              id={mod.id}
                              className="w-16 h-16 opacity-[0.20] dark:opacity-[0.22]"
                            />
                          </div>
                        </button>
                      ))}
                    </section>
                  ) : (
                    <div className="rounded-2xl bg-white dark:bg-[#2A2A2A] border border-dashed border-[#CBD5E1] dark:border-[#3A3A3A] p-6 text-center">
                      <p className="text-[14px] font-semibold text-[#1E1E1E] dark:text-[#F3F4F6]">
                        Nenhum módulo ativo na tela inicial
                      </p>
                      <p className="mt-1 text-[12.5px] text-[#64748B] dark:text-[#9CA3AF]">
                        Ative os módulos desejados na aba Módulos para personalizá-la.
                      </p>
                      <button
                        type="button"
                        onClick={() => setMainScreen('modules')}
                        className="mt-3.5 inline-flex items-center gap-1.5 rounded-full bg-[#FF6EA0] px-4 py-2 text-[12.5px] font-semibold text-white active:scale-95 transition-transform"
                      >
                        Gerenciar Módulos
                      </button>
                    </div>
                  )}
                </div>
              ) : (
                /* SUB-TAB: HISTÓRICO */
                <div className="space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-1.5 bg-[#EFEFEF] dark:bg-[#2A2A2A] p-1 rounded-xl">
                      {(['all', 'file', 'clipboard'] as const).map((f) => (
                        <button
                          key={f}
                          type="button"
                          onClick={() => setHistoryFilter(f)}
                          className={`px-3 py-1.5 rounded-lg text-[12px] font-semibold transition-colors ${
                            historyFilter === f
                              ? 'bg-white dark:bg-[#3A3A3A] text-[#1E1E1E] dark:text-white shadow-xs'
                              : 'text-[#64748B] dark:text-[#9CA3AF]'
                          }`}
                        >
                          {f === 'all' ? 'Tudo' : f === 'file' ? 'Arquivos' : 'Textos'}
                        </button>
                      ))}
                    </div>

                    {history.length > 0 && (
                      <button
                        type="button"
                        onClick={() => setHistory([])}
                        className="min-h-[36px] px-2.5 inline-flex items-center gap-1 rounded-full text-[12px] font-medium text-[#64748B] dark:text-[#9CA3AF] hover:text-[#C01C28] dark:hover:text-[#F66151] transition-colors"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                        Limpar
                      </button>
                    )}
                  </div>

                  {filteredHistory.length === 0 ? (
                    <div className="rounded-2xl bg-white dark:bg-[#2A2A2A] border border-[#E2E8F0] dark:border-[#3A3A3A] p-8 text-center">
                      <History className="w-8 h-8 mx-auto text-[#94A3B8] mb-2" />
                      <p className="text-[14px] font-semibold">Nenhuma atividade registrada</p>
                      <p className="text-[12px] text-[#64748B] dark:text-[#9CA3AF] mt-1">
                        Envie arquivos ou sincronize textos para vê-los aqui.
                      </p>
                    </div>
                  ) : (
                    <div className="rounded-2xl bg-white dark:bg-[#2A2A2A] border border-[#E2E8F0] dark:border-[#3A3A3A] divide-y divide-[#F1F5F9] dark:divide-[#363636] overflow-hidden">
                      {filteredHistory.map((item) => (
                        <div key={item.id} className="flex items-center gap-3 px-4 py-3">
                          <div
                            className={`h-9 w-9 rounded-full flex items-center justify-center shrink-0 ${
                              item.type === 'clipboard'
                                ? 'bg-[#F2EFFB] dark:bg-[#6366F1]/20 text-[#613583] dark:text-[#B8BDF9]'
                                : item.type === 'download'
                                ? 'bg-[#EAF9F1] dark:bg-[#26A269]/20 text-[#26A269] dark:text-[#8FF0A4]'
                                : 'bg-[#FFF0F5] dark:bg-[#FF6EA0]/20 text-[#D93870] dark:text-[#FF8BB3]'
                            }`}
                          >
                            {item.type === 'clipboard' ? (
                              <Clipboard className="w-4 h-4" />
                            ) : item.type === 'download' ? (
                              <Download className="w-4 h-4" />
                            ) : (
                              <Upload className="w-4 h-4" />
                            )}
                          </div>
                          <div className="min-w-0 flex-1">
                            <p className="text-[13.5px] font-semibold truncate">{item.title}</p>
                            <p className="text-[11.5px] text-[#64748B] dark:text-[#9CA3AF] truncate">
                              {item.deviceName} · {item.detail}
                            </p>
                          </div>
                          <span className="text-[11.5px] font-mono tabular-nums text-[#94A3B8] shrink-0">
                            {item.time}
                          </span>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </>
          ) : (
            /* SCREEN 3: MÓDULOS & CONFIGURAÇÕES */
            <div className="pt-2 space-y-5">
              <div className="flex items-center justify-between">
                <div>
                  <h1 className="text-[21px] font-bold tracking-tight">Módulos e Sistema</h1>
                  <p className="text-[12.5px] text-[#64748B] dark:text-[#9CA3AF]">
                    {enabledCatalog.length} de {MODULES_CATALOG.length} módulos ativos na tela inicial
                  </p>
                </div>
              </div>

              {/* GNOME Visual Theme Selector (3 Cards) */}
              <section aria-label="Aparência do aplicativo" className="space-y-2.5">
                <h2 className="text-[13px] font-semibold text-[#475569] dark:text-[#D1D5DB] px-1">
                  Aparência
                </h2>
                <div className="rounded-2xl bg-white dark:bg-[#2A2A2A] border border-[#E2E8F0] dark:border-[#3A3A3A] p-3.5">
                  <div className="grid grid-cols-3 gap-2.5">
                    {(
                      [
                        { id: 'system', label: 'Sistema' },
                        { id: 'light', label: 'Claro' },
                        { id: 'dark', label: 'Escuro' },
                      ] as const
                    ).map((opt) => {
                      const selected = themeMode === opt.id;
                      return (
                        <button
                          key={opt.id}
                          type="button"
                          onClick={() => setThemeMode(opt.id)}
                          className="flex flex-col items-center gap-2 text-center focus-visible:outline-none"
                        >
                          <div
                            className={`relative w-full aspect-[4/3] rounded-xl overflow-hidden border-2 transition-all duration-200 ${
                              selected
                                ? 'border-[#FF6EA0] ring-2 ring-[#FF6EA0]/25'
                                : 'border-[#E2E8F0] dark:border-[#3D3D3D] opacity-85 hover:opacity-100'
                            }`}
                          >
                            {opt.id === 'system' && (
                              <div className="relative h-full w-full flex">
                                {/* Left Half Light */}
                                <div className="w-1/2 h-full bg-[#F5F7FA] p-1.5 flex flex-col justify-between">
                                  <div className="h-2 w-full rounded-sm bg-white border border-slate-200" />
                                  <div className="h-5 w-full rounded bg-white border border-slate-200" />
                                </div>
                                {/* Right Half Dark */}
                                <div className="w-1/2 h-full bg-[#1E1E1E] p-1.5 flex flex-col justify-between">
                                  <div className="h-2 w-full rounded-sm bg-[#303030]" />
                                  <div className="h-5 w-full rounded bg-[#2C2C2C]" />
                                </div>
                              </div>
                            )}
                            {opt.id === 'light' && (
                              <div className="h-full w-full bg-[#F5F7FA] p-1.5 flex flex-col justify-between">
                                <div className="h-2.5 w-3/4 rounded-sm bg-white border border-slate-200" />
                                <div className="space-y-1">
                                  <div className="h-3 w-full rounded bg-white border border-slate-200" />
                                  <div className="h-3 w-2/3 rounded bg-[#FF6EA0]/25" />
                                </div>
                              </div>
                            )}
                            {opt.id === 'dark' && (
                              <div className="h-full w-full bg-[#1E1E1E] p-1.5 flex flex-col justify-between">
                                <div className="h-2.5 w-3/4 rounded-sm bg-[#333333]" />
                                <div className="space-y-1">
                                  <div className="h-3 w-full rounded bg-[#2C2C2C]" />
                                  <div className="h-3 w-2/3 rounded bg-[#FF6EA0]/35" />
                                </div>
                              </div>
                            )}

                            {selected && (
                              <span className="absolute bottom-1 right-1 h-4 w-4 rounded-full bg-[#FF6EA0] text-white flex items-center justify-center shadow-xs">
                                <Check className="w-2.5 h-2.5" strokeWidth={3} />
                              </span>
                            )}
                          </div>
                          <span
                            className={`text-[12px] font-medium ${
                              selected
                                ? 'text-[#D93870] dark:text-[#FF8BB3] font-semibold'
                                : 'text-[#475569] dark:text-[#D1D5DB]'
                            }`}
                          >
                            {opt.label}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                </div>
              </section>

              {/* AdwPreferencesGroup: 8 Modules List */}
              <section aria-label="Lista de módulos" className="space-y-2.5">
                <div className="flex items-center justify-between px-1">
                  <h2 className="text-[13px] font-semibold text-[#475569] dark:text-[#D1D5DB]">
                    Módulos Disponíveis
                  </h2>
                  <button
                    type="button"
                    onClick={handleResetModules}
                    className="inline-flex items-center gap-1 text-[12px] font-semibold text-[#D93870] dark:text-[#FF8BB3] hover:underline"
                  >
                    <RotateCcw className="w-3 h-3" />
                    Redefinir padrão
                  </button>
                </div>

                <div className="rounded-2xl bg-white dark:bg-[#2A2A2A] border border-[#E2E8F0] dark:border-[#3A3A3A] divide-y divide-[#F1F5F9] dark:divide-[#363636] overflow-hidden">
                  {MODULES_CATALOG.map((mod) => {
                    const isOn = enabledModules[mod.id];
                    return (
                      <div
                        key={mod.id}
                        onClick={() =>
                          setEnabledModules((prev) => ({
                            ...prev,
                            [mod.id]: !prev[mod.id],
                          }))
                        }
                        className="flex items-center justify-between gap-3 px-4 py-3.5 cursor-pointer hover:bg-slate-50/80 dark:hover:bg-[#303030] transition-colors"
                      >
                        <div className="flex items-center gap-3 min-w-0">
                          <div
                            className={`h-9 w-9 rounded-full flex items-center justify-center shrink-0 shadow-xs ${mod.iconBgLight} ${mod.iconBgDark}`}
                          >
                            <ModuleBadgeIcon id={mod.id} />
                          </div>
                          <div className="min-w-0">
                            <p className="text-[14px] font-semibold text-[#1E1E1E] dark:text-[#F3F4F6] truncate">
                              {mod.name}
                            </p>
                            <p className="text-[11.5px] text-[#64748B] dark:text-[#9CA3AF] truncate">
                              {mod.description}
                            </p>
                          </div>
                        </div>

                        <AdwaitaSwitch
                          checked={isOn}
                          label={`Ativar módulo ${mod.name}`}
                          onChange={(next) =>
                            setEnabledModules((prev) => ({ ...prev, [mod.id]: next }))
                          }
                        />
                      </div>
                    );
                  })}
                </div>
              </section>
            </div>
          )}
          </div>
        </main>

        {/* Subtle Toast Notification */}
        {toastMsg && (
          <div className="pointer-events-none fixed bottom-[calc(5.5rem+env(safe-area-inset-bottom,0px))] inset-x-5 z-40 flex justify-center">
            <div className="rounded-full bg-[#1E1E1E]/92 dark:bg-[#F3F4F6]/95 text-white dark:text-[#1E1E1E] px-4 py-2 text-[12px] font-medium shadow-lg backdrop-blur-md">
              {toastMsg}
            </div>
          </div>
        )}

        {/* Fixed Bottom Navigation Bar (3 main items with elevated center circular action) */}
        <nav
          aria-label="Navegação principal"
          className="fixed bottom-0 inset-x-0 z-30 min-h-[68px] bg-white/95 dark:bg-[#252525]/95 backdrop-blur-md border-t border-[#E2E8F0] dark:border-[#383838] px-6 sm:px-10 pt-1.5 pb-[calc(env(safe-area-inset-bottom,0px)+8px)] pl-[calc(env(safe-area-inset-left,0px)+1.5rem)] pr-[calc(env(safe-area-inset-right,0px)+1.5rem)] flex items-center justify-between"
        >
          {/* Left Tab: Dispositivo */}
          <button
            type="button"
            onClick={() => setMainScreen('device')}
            className={`min-h-[48px] min-w-[76px] flex flex-col items-center justify-center gap-1 transition-colors ${
              mainScreen === 'device'
                ? 'text-[#FF6EA0]'
                : 'text-[#64748B] dark:text-[#9CA3AF] hover:text-[#1E1E1E] dark:hover:text-white'
            }`}
          >
            <Smartphone className="w-[21px] h-[21px]" strokeWidth={mainScreen === 'device' ? 2.3 : 1.9} />
            <span className="text-[11px] font-semibold tracking-tight">Dispositivo</span>
          </button>

          {/* Center Elevated Circular Quick Send Button (#FF6EA0) */}
          <div className="relative -mt-8 flex flex-col items-center">
            <div className="p-1.5 rounded-full bg-[#FAFAFA] dark:bg-[#1E1E1E] border border-[#E2E8F0] dark:border-[#383838]">
              <button
                type="button"
                onClick={() => setShowQuickSendModal(true)}
                aria-label="Envio Rápido"
                className="h-[52px] w-[52px] rounded-full bg-[#FF6EA0] text-white shadow-[0_8px_20px_rgba(255,110,160,0.42)] hover:brightness-105 active:scale-95 transition-all duration-200 flex items-center justify-center focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-offset-2 focus-visible:ring-[#FF6EA0]"
              >
                <Send className="w-[22px] h-[22px] -translate-x-[1px] translate-y-[1px]" strokeWidth={2.2} />
              </button>
            </div>
          </div>

          {/* Right Tab: Módulos */}
          <button
            type="button"
            onClick={() => setMainScreen('modules')}
            className={`min-h-[48px] min-w-[76px] flex flex-col items-center justify-center gap-1 transition-colors ${
              mainScreen === 'modules'
                ? 'text-[#FF6EA0]'
                : 'text-[#64748B] dark:text-[#9CA3AF] hover:text-[#1E1E1E] dark:hover:text-white'
            }`}
          >
            <SlidersHorizontal className="w-[21px] h-[21px]" strokeWidth={mainScreen === 'modules' ? 2.3 : 1.9} />
            <span className="text-[11px] font-semibold tracking-tight">Módulos</span>
          </button>
        </nav>

        {/* ================================================================== */}
        {/* BOTTOM SHEET: MODULE INTERACTIVE CONTROLS                          */}
        {/* ================================================================== */}
        {activeSheet && activeModuleMeta && (
          <SwipeableBottomSheet
            maxHeightClass="max-h-[82%]"
            onClose={() => setActiveSheet(null)}
          >
              {/* Sheet Header */}
              <div className="flex items-center justify-between px-5 py-3 border-b border-[#E2E8F0] dark:border-[#363636] shrink-0 touch-none">
                <div className="flex items-center gap-3 min-w-0">
                  <div
                    className={`h-9 w-9 rounded-full flex items-center justify-center shrink-0 ${activeModuleMeta.iconBgLight} ${activeModuleMeta.iconBgDark}`}
                  >
                    <ModuleBadgeIcon id={activeModuleMeta.id} />
                  </div>
                  <div className="min-w-0">
                    <h3 className="text-[16px] font-bold truncate">{activeModuleMeta.name}</h3>
                    <p className="text-[11.5px] text-[#64748B] dark:text-[#9CA3AF] truncate">
                      {activeDevice.name}
                    </p>
                  </div>
                </div>

                <button
                  type="button"
                  onClick={() => setActiveSheet(null)}
                  aria-label="Fechar painel"
                  className="h-9 w-9 rounded-full bg-[#EFEFEF] dark:bg-[#363636] flex items-center justify-center text-[#475569] dark:text-[#D1D5DB] hover:bg-[#E2E8F0] dark:hover:bg-[#454545] transition-colors"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              {/* Sheet Body */}
              <div data-sheet-scroll className="flex-1 overflow-y-auto no-scrollbar overscroll-contain p-5 space-y-4">
                {/* 1. FILE TRANSFER */}
                {activeSheet === 'files' && (
                  <>
                    <div
                      onDragOver={(e) => e.preventDefault()}
                      onDrop={(e) => {
                        e.preventDefault();
                        const dropped = e.dataTransfer.files?.[0];
                        if (dropped) {
                          enqueueSimulatedTransfer(
                            dropped.name,
                            'file',
                            `${Math.max(0.1, dropped.size / 1048576).toFixed(1)} MB`
                          );
                        }
                      }}
                      onClick={() =>
                        enqueueSimulatedTransfer('Foto_Documento_04.jpg', 'file', '2,1 MB')
                      }
                      className="cursor-pointer rounded-2xl border-2 border-dashed border-[#F7B2CA] dark:border-[#FF6EA0]/50 bg-[#FFF0F5]/65 dark:bg-[#FF6EA0]/10 p-5 text-center hover:bg-[#FFF0F5] dark:hover:bg-[#FF6EA0]/20 transition-colors"
                    >
                      <CloudUpload className="w-8 h-8 mx-auto text-[#FF6EA0] mb-2" />
                      <p className="text-[13.5px] font-semibold">
                        Arraste arquivos ou toque para enviar
                      </p>
                      <p className="text-[11.5px] text-[#64748B] dark:text-[#9CA3AF] mt-0.5">
                        Conexão direta LAN · Sem limite de tamanho
                      </p>
                    </div>

                    <div className="grid grid-cols-3 gap-2">
                      <button
                        type="button"
                        onClick={() =>
                          enqueueSimulatedTransfer('Apresentacao_Q4.pdf', 'file', '4,6 MB')
                        }
                        className="rounded-xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3F3F3F] py-2.5 px-2 flex flex-col items-center gap-1.5 text-[12px] font-semibold hover:border-[#FF6EA0] transition-colors"
                      >
                        <FileText className="w-4 h-4 text-[#FF6EA0]" />
                        Arquivos
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          enqueueSimulatedTransfer('Projetos_UI.tar.gz', 'folder', '18,4 MB')
                        }
                        className="rounded-xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3F3F3F] py-2.5 px-2 flex flex-col items-center gap-1.5 text-[12px] font-semibold hover:border-[#FF6EA0] transition-colors"
                      >
                        <Folder className="w-4 h-4 text-[#E66100]" />
                        Pastas
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          enqueueSimulatedTransfer('App_Debug_v2.apk', 'apk', '12,2 MB')
                        }
                        className="rounded-xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3F3F3F] py-2.5 px-2 flex flex-col items-center gap-1.5 text-[12px] font-semibold hover:border-[#FF6EA0] transition-colors"
                      >
                        <Package className="w-4 h-4 text-[#26A269]" />
                        APKs
                      </button>
                    </div>

                    <div className="space-y-2">
                      <p className="text-[12px] font-semibold text-[#64748B] dark:text-[#9CA3AF]">
                        Fila de Transferência
                      </p>
                      <div className="space-y-2">
                        {transferQueue.map((item) => (
                          <div
                            key={item.id}
                            className="rounded-xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-3"
                          >
                            <div className="flex items-center justify-between gap-2 text-[13px]">
                              <span className="font-semibold truncate">{item.name}</span>
                              <span className="text-[11.5px] font-mono tabular-nums text-[#64748B] dark:text-[#9CA3AF] shrink-0">
                                {item.size} · {item.progress}%
                              </span>
                            </div>
                            <div className="mt-2 h-1.5 w-full rounded-full bg-[#E2E8F0] dark:bg-[#444444] overflow-hidden">
                              <div
                                className={`h-full rounded-full transition-all duration-200 ${
                                  item.status === 'done'
                                    ? 'bg-[#26A269] dark:bg-[#57E389]'
                                    : 'bg-[#FF6EA0]'
                                }`}
                                style={{ width: `${item.progress}%` }}
                              />
                            </div>
                          </div>
                        ))}
                      </div>
                    </div>

                    <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] px-4 py-3 flex items-center justify-between gap-3">
                      <div>
                        <p className="text-[13.5px] font-semibold">Recebimento Rápido</p>
                        <p className="text-[11.5px] text-[#64748B] dark:text-[#9CA3AF]">
                          Aceitar automaticamente de dispositivos confiáveis
                        </p>
                      </div>
                      <AdwaitaSwitch
                        checked={autoAcceptFiles}
                        onChange={setAutoAcceptFiles}
                        label="Recebimento Rápido"
                      />
                    </div>
                  </>
                )}

                {/* 2. WEB SHARE / QR */}
                {activeSheet === 'webshare' && (
                  <>
                    <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] px-4 py-3 flex items-center justify-between gap-3">
                      <div>
                        <p className="text-[14px] font-semibold">Servidor HTTP Temporário</p>
                        <p className="text-[11.5px] text-[#64748B] dark:text-[#9CA3AF]">
                          Compartilhe com dispositivos sem o aplicativo
                        </p>
                      </div>
                      <AdwaitaSwitch
                        checked={webServerOn}
                        onChange={setWebServerOn}
                        label="Servidor HTTP Temporário"
                      />
                    </div>

                    <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-5 flex flex-col items-center text-center">
                      <StylizedQRCode active={webServerOn} />
                      <p className="mt-3 text-[12.5px] text-[#64748B] dark:text-[#9CA3AF]">
                        {webServerOn
                          ? 'Escaneie com a câmera de qualquer celular ou abra no navegador:'
                          : 'Ligue o servidor local acima para ativar o endereço.'}
                      </p>

                      <div className="mt-3 w-full flex items-center gap-2 rounded-xl bg-[#F4F6F9] dark:bg-[#232323] border border-[#E2E8F0] dark:border-[#3A3A3A] px-3 py-2">
                        <LinkIcon className="w-4 h-4 text-[#0891B2] shrink-0" />
                        <span className="font-mono text-[12px] truncate flex-1 text-left">
                          http://{activeDevice.ip}:53317
                        </span>
                        <button
                          type="button"
                          disabled={!webServerOn}
                          onClick={() => {
                            handleCopyText(`http://${activeDevice.ip}:53317`, () => {
                              setCopiedUrl(true);
                              setTimeout(() => setCopiedUrl(false), 1800);
                            });
                          }}
                          className="rounded-full bg-[#FF6EA0] disabled:opacity-40 text-white px-3 py-1.5 text-[11.5px] font-semibold shrink-0 flex items-center gap-1"
                        >
                          {copiedUrl ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                          {copiedUrl ? 'Copiado' : 'Copiar link'}
                        </button>
                      </div>
                    </div>
                  </>
                )}

                {/* 3. CLIPBOARD & QUICK TEXT */}
                {activeSheet === 'clipboard' && (
                  <>
                    <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-4 space-y-3">
                      <div className="flex items-center justify-between">
                        <span className="text-[12px] font-semibold text-[#64748B] dark:text-[#9CA3AF]">
                          Área de transferência atual
                        </span>
                        <button
                          type="button"
                          onClick={() => {
                            handleCopyText(clipboardText, () => {
                              setCopiedClip(true);
                              setTimeout(() => setCopiedClip(false), 1800);
                              showToast('Copiado para este aparelho');
                            });
                          }}
                          className="inline-flex items-center gap-1.5 rounded-full bg-[#F2EFFB] dark:bg-[#6366F1]/25 text-[#4C3585] dark:text-[#B8BDF9] px-3 py-1.5 text-[12px] font-semibold"
                        >
                          {copiedClip ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                          {copiedClip ? 'Copiado!' : 'Copiar para este aparelho'}
                        </button>
                      </div>
                      <p className="rounded-xl bg-[#F6F8FA] dark:bg-[#222222] p-3 font-mono text-[12.5px] break-all">
                        {clipboardText}
                      </p>
                    </div>

                    <div className="flex items-center gap-2">
                      <input
                        type="text"
                        value={clipboardDraft}
                        onChange={(e) => setClipboardDraft(e.target.value)}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') handlePushClipboard();
                        }}
                        placeholder="Enviar nota ou link instantâneo..."
                        className="flex-1 h-11 rounded-xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3F3F3F] px-3.5 text-[13px] focus:outline-none focus:border-[#FF6EA0]"
                      />
                      <button
                        type="button"
                        onClick={handlePushClipboard}
                        className="h-11 px-4 rounded-xl bg-[#FF6EA0] text-white text-[13px] font-semibold shrink-0"
                      >
                        Enviar
                      </button>
                    </div>

                    <div className="space-y-2">
                      <p className="text-[12px] font-semibold text-[#64748B] dark:text-[#9CA3AF]">
                        Últimos 3 itens copiados
                      </p>
                      <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] divide-y divide-[#F1F5F9] dark:divide-[#3B3B3B]">
                        {clipboardHistory.map((item, idx) => (
                          <button
                            key={`${item}-${idx}`}
                            type="button"
                            onClick={() => {
                              setClipboardText(item);
                              handleCopyText(item);
                              showToast('Item restaurado e copiado');
                            }}
                            className="w-full px-3.5 py-2.5 flex items-center justify-between gap-3 text-left hover:bg-slate-50 dark:hover:bg-[#383838] transition-colors"
                          >
                            <span className="font-mono text-[12px] truncate">{item}</span>
                            <Copy className="w-3.5 h-3.5 text-[#94A3B8] shrink-0" />
                          </button>
                        ))}
                      </div>
                    </div>
                  </>
                )}

                {/* 4. NOTIFICATIONS & SMS */}
                {activeSheet === 'notifications' && (
                  <>
                    <div className="flex items-center justify-between">
                      <span className="text-[12.5px] font-semibold text-[#64748B] dark:text-[#9CA3AF]">
                        Espelhamento ativo ({notifications.length})
                      </span>
                      {notifications.length > 0 && (
                        <button
                          type="button"
                          onClick={() => setNotifications([])}
                          className="rounded-full bg-[#EFEFEF] dark:bg-[#363636] px-3 py-1.5 text-[12px] font-semibold text-[#475569] dark:text-[#D1D5DB] hover:text-[#C01C28]"
                        >
                          Limpar todas
                        </button>
                      )}
                    </div>

                    {notifications.length === 0 ? (
                      <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-7 text-center">
                        <BellOff className="w-7 h-7 mx-auto text-[#94A3B8] mb-2" />
                        <p className="text-[13.5px] font-semibold">Tudo limpo por aqui</p>
                        <button
                          type="button"
                          onClick={() => setNotifications(INITIAL_NOTIFICATIONS)}
                          className="mt-3 rounded-full bg-[#FF6EA0]/15 text-[#D93870] dark:text-[#FF8BB3] px-3.5 py-1.5 text-[12px] font-semibold"
                        >
                          Restaurar exemplos
                        </button>
                      </div>
                    ) : (
                      <div className="space-y-2.5">
                        {notifications.map((n) => (
                          <div
                            key={n.id}
                            className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-3.5 space-y-2.5"
                          >
                            <div className="flex items-start justify-between gap-2">
                              <div>
                                <p className="text-[11.5px] font-semibold text-[#E66100] dark:text-[#FFBE6F]">
                                  {n.app} · {n.time}
                                </p>
                                <p className="text-[13.5px] font-bold mt-0.5">{n.sender}</p>
                              </div>
                              <button
                                type="button"
                                onClick={() =>
                                  setNotifications((prev) => prev.filter((item) => item.id !== n.id))
                                }
                                aria-label="Dispensar notificação"
                                className="h-7 w-7 rounded-full hover:bg-slate-100 dark:hover:bg-[#3D3D3D] flex items-center justify-center text-[#94A3B8]"
                              >
                                <X className="w-3.5 h-3.5" />
                              </button>
                            </div>
                            <p className="text-[12.5px] text-[#475569] dark:text-[#D1D5DB]">
                              {n.text}
                            </p>

                            {n.replied ? (
                              <p className="text-[11.5px] font-medium text-[#26A269] dark:text-[#8FF0A4]">
                                Respondido: &ldquo;{n.replied}&rdquo;
                              </p>
                            ) : (
                              <div className="flex items-center gap-2 pt-1">
                                <input
                                  type="text"
                                  value={replyDrafts[n.id] ?? ''}
                                  onChange={(e) =>
                                    setReplyDrafts((prev) => ({ ...prev, [n.id]: e.target.value }))
                                  }
                                  onKeyDown={(e) => {
                                    if (e.key === 'Enter') handleReplyNotification(n.id);
                                  }}
                                  placeholder="Resposta rápida..."
                                  className="flex-1 h-9 rounded-xl bg-[#F4F6F9] dark:bg-[#232323] border border-[#E2E8F0] dark:border-[#3D3D3D] px-3 text-[12px] focus:outline-none focus:border-[#FF6EA0]"
                                />
                                <button
                                  type="button"
                                  onClick={() => handleReplyNotification(n.id)}
                                  className="h-9 px-3 rounded-xl bg-[#FF6EA0] text-white text-[12px] font-semibold"
                                >
                                  Enviar
                                </button>
                              </div>
                            )}
                          </div>
                        ))}
                      </div>
                    )}
                  </>
                )}

                {/* 5. MEDIA & VOLUME CONTROLS */}
                {activeSheet === 'media' && (
                  <>
                    <div className="rounded-3xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-4 space-y-4">
                      <div className="flex items-center gap-3.5">
                        {/* Stylized Album Art */}
                        <div
                          className="h-16 w-16 rounded-2xl shrink-0 flex items-center justify-center shadow-sm"
                          style={{
                            background: `linear-gradient(135deg, ${currentTrack.palette[0]}, ${currentTrack.palette[1]})`,
                          }}
                        >
                          <Music className="w-7 h-7 text-white/90" />
                        </div>
                        <div className="min-w-0 flex-1">
                          <h4 className="text-[15.5px] font-bold truncate">{currentTrack.title}</h4>
                          <p className="text-[12.5px] text-[#64748B] dark:text-[#9CA3AF] truncate">
                            {currentTrack.artist}
                          </p>
                          <p className="text-[11px] text-[#94A3B8] truncate mt-0.5">
                            {currentTrack.album} · {currentTrack.duration}
                          </p>
                        </div>
                      </div>

                      {/* Playback Controls */}
                      <div className="flex items-center justify-center gap-5 pt-1">
                        <button
                          type="button"
                          onClick={() =>
                            setTrackIdx((i) => (i - 1 + INITIAL_TRACKS.length) % INITIAL_TRACKS.length)
                          }
                          aria-label="Faixa anterior"
                          className="h-11 w-11 rounded-full bg-[#F1F5F9] dark:bg-[#3B3B3B] flex items-center justify-center hover:scale-105 active:scale-95 transition-transform"
                        >
                          <SkipBack className="w-5 h-5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setIsPlaying((p) => !p)}
                          aria-label={isPlaying ? 'Pausar' : 'Reproduzir'}
                          className="h-14 w-14 rounded-full bg-[#FF6EA0] text-white flex items-center justify-center shadow-md hover:brightness-105 active:scale-95 transition-all"
                        >
                          {isPlaying ? (
                            <Pause className="w-6 h-6" />
                          ) : (
                            <Play className="w-6 h-6 translate-x-[1px]" />
                          )}
                        </button>
                        <button
                          type="button"
                          onClick={() => setTrackIdx((i) => (i + 1) % INITIAL_TRACKS.length)}
                          aria-label="Próxima faixa"
                          className="h-11 w-11 rounded-full bg-[#F1F5F9] dark:bg-[#3B3B3B] flex items-center justify-center hover:scale-105 active:scale-95 transition-transform"
                        >
                          <SkipForward className="w-5 h-5" />
                        </button>
                      </div>
                    </div>

                    {/* Remote PC Volume Slider */}
                    <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-4 space-y-3">
                      <div className="flex items-center justify-between">
                        <span className="text-[13px] font-semibold">
                          Volume de {activeDevice.name}
                        </span>
                        <span className="font-mono text-[12.5px] tabular-nums font-semibold text-[#D93870] dark:text-[#FF8BB3]">
                          {isMuted ? 'Mudo' : `${pcVolume}%`}
                        </span>
                      </div>

                      <div className="flex items-center gap-3">
                        <button
                          type="button"
                          onClick={() => setIsMuted((m) => !m)}
                          aria-label={isMuted ? 'Ativar som' : 'Silenciar'}
                          className="h-10 w-10 rounded-full bg-[#F1F5F9] dark:bg-[#3B3B3B] flex items-center justify-center shrink-0"
                        >
                          {isMuted || pcVolume === 0 ? (
                            <VolumeX className="w-4.5 h-4.5 text-[#C01C28] dark:text-[#F66151]" />
                          ) : (
                            <Volume2 className="w-4.5 h-4.5 text-[#FF6EA0]" />
                          )}
                        </button>
                        <input
                          type="range"
                          min={0}
                          max={100}
                          value={isMuted ? 0 : pcVolume}
                          onChange={(e) => {
                            setIsMuted(false);
                            setPcVolume(Number(e.target.value));
                          }}
                          className="w-full accent-[#FF6EA0] cursor-pointer"
                        />
                      </div>
                    </div>
                  </>
                )}

                {/* 6. CALLS & FIND PHONE */}
                {activeSheet === 'calls' && (
                  <>
                    <div className="rounded-3xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-6 flex flex-col items-center text-center">
                      <div className="relative h-20 w-20 flex items-center justify-center mb-4">
                        {isRinging && (
                          <>
                            <span className="animate-sonar absolute inset-0 rounded-full bg-[#E01B24]/30" />
                            <span
                              className="animate-sonar absolute inset-0 rounded-full bg-[#E01B24]/25"
                              style={{ animationDelay: '0.55s' }}
                            />
                          </>
                        )}
                        <div
                          className={`relative z-10 h-16 w-16 rounded-full flex items-center justify-center transition-colors ${
                            isRinging
                              ? 'bg-[#E01B24] text-white'
                              : 'bg-[#EAF9F1] dark:bg-[#26A269]/20 text-[#26A269] dark:text-[#8FF0A4]'
                          }`}
                        >
                          <Radio className="w-7 h-7" />
                        </div>
                      </div>

                      <p className="text-[14px] font-semibold">
                        {isRinging
                          ? `Tocando alto-falante de ${activeDevice.name}...`
                          : 'Emitir alerta sonoro ignorando o modo silencioso'}
                      </p>

                      <button
                        type="button"
                        onClick={() => setIsRinging((r) => !r)}
                        className={`mt-4 w-full py-3.5 px-5 rounded-full text-[13.5px] font-bold text-white shadow-sm active:scale-[0.98] transition-all ${
                          isRinging
                            ? 'bg-[#1E1E1E] dark:bg-[#4B5563]'
                            : 'bg-[#E01B24] hover:bg-[#C01C28]'
                        }`}
                      >
                        {isRinging
                          ? 'Parar Toque Agora'
                          : 'Fazer Dispositivo Tocar no Volume Máximo'}
                      </button>
                    </div>

                    <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] px-4 py-3.5 flex items-center justify-between gap-3">
                      <div>
                        <p className="text-[13.5px] font-semibold">Pausar mídia ao receber chamadas</p>
                        <p className="text-[11.5px] text-[#64748B] dark:text-[#9CA3AF]">
                          Silencia o player do PC durante ligações
                        </p>
                      </div>
                      <AdwaitaSwitch
                        checked={pauseMediaOnCall}
                        onChange={setPauseMediaOnCall}
                        label="Pausar mídia ao receber chamadas"
                      />
                    </div>
                  </>
                )}

                {/* 7. REMOTE STORAGE (SFTP EXPLORER) */}
                {activeSheet === 'storage' && (
                  <>
                    <div className="flex items-center justify-between rounded-xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] px-3 py-2">
                      <div className="flex items-center gap-2 min-w-0">
                        {activeFolder ? (
                          <button
                            type="button"
                            onClick={() => setCurrentFolderId(null)}
                            className="h-8 w-8 rounded-full hover:bg-slate-100 dark:hover:bg-[#3C3C3C] flex items-center justify-center shrink-0"
                            aria-label="Voltar para pasta Home"
                          >
                            <ArrowLeft className="w-4 h-4" />
                          </button>
                        ) : (
                          <HardDrive className="w-4 h-4 text-[#FF6EA0] ml-1 shrink-0" />
                        )}
                        <span className="font-mono text-[12px] truncate">
                          /home/usuario{activeFolder ? `/${activeFolder.name}` : ''}
                        </span>
                      </div>
                    </div>

                    <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] divide-y divide-[#F1F5F9] dark:divide-[#3B3B3B] overflow-hidden">
                      {!activeFolder
                        ? REMOTE_FILESYSTEM.map((folder) => (
                            <button
                              key={folder.id}
                              type="button"
                              onClick={() => setCurrentFolderId(folder.id)}
                              className="w-full px-4 py-3 flex items-center justify-between gap-3 text-left hover:bg-slate-50 dark:hover:bg-[#383838] transition-colors"
                            >
                              <div className="flex items-center gap-3 min-w-0">
                                <Folder className="w-5 h-5 text-[#FF6EA0] shrink-0" />
                                <div className="min-w-0">
                                  <p className="text-[13.5px] font-semibold truncate">{folder.name}</p>
                                  <p className="text-[11px] text-[#64748B] dark:text-[#9CA3AF]">
                                    {folder.children?.length ?? 0} itens · {folder.modified}
                                  </p>
                                </div>
                              </div>
                              <ChevronRight className="w-4 h-4 text-[#94A3B8] shrink-0" />
                            </button>
                          ))
                        : (activeFolder.children ?? []).map((file) => {
                            const isDownloading = downloadingFileId === file.id;
                            return (
                              <button
                                key={file.id}
                                type="button"
                                onClick={() => handleDownloadRemoteFile(file)}
                                className="w-full px-4 py-3 flex items-center justify-between gap-3 text-left hover:bg-slate-50 dark:hover:bg-[#383838] transition-colors"
                              >
                                <div className="flex items-center gap-3 min-w-0">
                                  {file.name.endsWith('.png') || file.name.endsWith('.jpg') ? (
                                    <FileImage className="w-5 h-5 text-[#26A269] shrink-0" />
                                  ) : file.name.endsWith('.zip') || file.name.endsWith('.tar.gz') ? (
                                    <FileArchive className="w-5 h-5 text-[#E66100] shrink-0" />
                                  ) : file.name.endsWith('.json') || file.name.endsWith('.md') ? (
                                    <FileCode className="w-5 h-5 text-[#813D9C] shrink-0" />
                                  ) : (
                                    <FileText className="w-5 h-5 text-[#FF6EA0] shrink-0" />
                                  )}
                                  <div className="min-w-0">
                                    <p className="text-[13px] font-semibold truncate">{file.name}</p>
                                    <p className="text-[11px] text-[#64748B] dark:text-[#9CA3AF]">
                                      {file.size} · {file.modified}
                                    </p>
                                  </div>
                                </div>
                                <span className="rounded-full bg-[#FFF0F5] dark:bg-[#FF6EA0]/20 text-[#D93870] dark:text-[#FF8BB3] p-2 shrink-0">
                                  {isDownloading ? (
                                    <RefreshCw className="w-4 h-4 animate-spin" />
                                  ) : (
                                    <Download className="w-4 h-4" />
                                  )}
                                </span>
                              </button>
                            );
                          })}
                    </div>
                  </>
                )}

                {/* 8. SCREEN MIRRORING */}
                {activeSheet === 'mirror' && (
                  <>
                    <div className="grid grid-cols-2 gap-2.5">
                      <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-3 space-y-2">
                        <span className="text-[11.5px] font-semibold text-[#64748B] dark:text-[#9CA3AF]">
                          Qualidade
                        </span>
                        <div className="flex flex-col gap-1.5">
                          {(['1080p', '720p'] as const).map((q) => (
                            <button
                              key={q}
                              type="button"
                              onClick={() => setMirrorQuality(q)}
                              className={`py-1.5 px-2.5 rounded-lg text-[12px] font-semibold text-left transition-colors ${
                                mirrorQuality === q
                                  ? 'bg-[#FF6EA0] text-white'
                                  : 'bg-[#F4F6F9] dark:bg-[#242424] text-[#475569] dark:text-[#D1D5DB]'
                              }`}
                            >
                              {q === '1080p' ? '1080p 60fps' : '720p Economia'}
                            </button>
                          ))}
                        </div>
                      </div>

                      <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-3 space-y-2">
                        <span className="text-[11.5px] font-semibold text-[#64748B] dark:text-[#9CA3AF]">
                          Área de Captura
                        </span>
                        <div className="flex flex-col gap-1.5">
                          {(['full', 'window'] as const).map((sc) => (
                            <button
                              key={sc}
                              type="button"
                              onClick={() => setMirrorScope(sc)}
                              className={`py-1.5 px-2.5 rounded-lg text-[12px] font-semibold text-left transition-colors ${
                                mirrorScope === sc
                                  ? 'bg-[#FF6EA0] text-white'
                                  : 'bg-[#F4F6F9] dark:bg-[#242424] text-[#475569] dark:text-[#D1D5DB]'
                              }`}
                            >
                              {sc === 'full' ? 'Tela Inteira' : 'Apenas uma Janela'}
                            </button>
                          ))}
                        </div>
                      </div>
                    </div>

                    {isMirroring && (
                      <div className="rounded-2xl overflow-hidden border border-[#FF6EA0]/40 bg-[#261620] p-3 text-white space-y-2">
                        <div className="flex items-center justify-between text-[11px] font-mono">
                          <span>GNOME Wayland · {mirrorQuality}</span>
                          <span className="text-[#57E389]">12 ms · 60 fps</span>
                        </div>
                        {/* Simulated Mirrored GNOME Desktop */}
                        <div className="rounded-xl bg-gradient-to-br from-[#FF6EA0] to-[#5C1F38] h-32 p-2.5 flex flex-col justify-between">
                          <div className="flex items-center justify-between px-2 py-0.5 rounded bg-black/35 text-[9px]">
                            <span>Atividades</span>
                            <span>23:24</span>
                            <span>Wi-Fi · Vol</span>
                          </div>
                          <div className="mx-auto w-4/5 rounded-lg bg-[#242424]/95 border border-white/10 p-2">
                            <div className="h-1.5 w-12 rounded bg-white/40 mb-1.5" />
                            <div className="h-1.5 w-28 rounded bg-[#FF6EA0]/70 mb-1" />
                            <div className="h-1.5 w-20 rounded bg-white/25" />
                          </div>
                          <div className="mx-auto flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-black/45">
                            <span className="h-2 w-2 rounded-full bg-[#FF6EA0]" />
                            <span className="h-2 w-2 rounded-full bg-[#57E389]" />
                            <span className="h-2 w-2 rounded-full bg-[#FFBE6F]" />
                          </div>
                        </div>
                      </div>
                    )}

                    <button
                      type="button"
                      onClick={() => {
                        setIsMirroring((m) => !m);
                        showToast(
                          !isMirroring ? 'Espelhamento iniciado' : 'Espelhamento encerrado'
                        );
                      }}
                      className={`w-full py-3.5 px-5 rounded-full text-[13.5px] font-bold text-white transition-all active:scale-[0.98] ${
                        isMirroring
                          ? 'bg-[#C01C28] hover:bg-[#A51D2D]'
                          : 'bg-[#813D9C] hover:bg-[#6A3084]'
                      }`}
                    >
                      {isMirroring ? 'Encerrar Transmissão' : 'Iniciar Transmissão'}
                    </button>
                  </>
                )}
              </div>
          </SwipeableBottomSheet>
        )}

        {/* ================================================================== */}
        {/* MODAL: DEVICE SWITCHER / CONNECTION MANAGER                        */}
        {/* ================================================================== */}
        {showDevicePicker && (
          <SwipeableBottomSheet onClose={() => setShowDevicePicker(false)}>
            <div className="px-5 pt-2 pb-5 space-y-4">
              <div className="flex items-center justify-between touch-none">
                <h3 className="text-[16px] font-bold">Dispositivos Pareados</h3>
                <button
                  type="button"
                  onClick={() => setShowDevicePicker(false)}
                  className="h-8 w-8 rounded-full bg-[#EFEFEF] dark:bg-[#363636] flex items-center justify-center"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] divide-y divide-[#F1F5F9] dark:divide-[#3B3B3B] overflow-hidden">
                {devices.map((dev, idx) => {
                  const isCurrent = idx === activeDeviceIndex;
                  return (
                    <div
                      key={dev.id}
                      className="flex items-center justify-between gap-3 px-4 py-3"
                    >
                      <button
                        type="button"
                        onClick={() => {
                          setActiveDeviceIndex(idx);
                          setShowDevicePicker(false);
                        }}
                        className="flex items-center gap-3 min-w-0 flex-1 text-left"
                      >
                        <div
                          className={`h-9 w-9 rounded-full flex items-center justify-center shrink-0 ${
                            isCurrent
                              ? 'bg-[#FF6EA0] text-white'
                              : 'bg-[#F1F5F9] dark:bg-[#3D3D3D] text-[#475569] dark:text-[#D1D5DB]'
                          }`}
                        >
                          {dev.type === 'desktop' ? (
                            <Monitor className="w-4 h-4" />
                          ) : dev.type === 'laptop' ? (
                            <Laptop className="w-4 h-4" />
                          ) : (
                            <Smartphone className="w-4 h-4" />
                          )}
                        </div>
                        <div className="min-w-0">
                          <p className="text-[13.5px] font-semibold truncate">{dev.name}</p>
                          <p className="text-[11.5px] text-[#64748B] dark:text-[#9CA3AF] truncate">
                            {dev.connected ? `Online · ${dev.ip}` : 'Desconectado'}
                          </p>
                        </div>
                      </button>

                      <button
                        type="button"
                        onClick={() => toggleDeviceConnection(dev.id)}
                        className={`rounded-full px-3 py-1.5 text-[11.5px] font-semibold shrink-0 transition-colors ${
                          dev.connected
                            ? 'bg-[#EAF9F1] dark:bg-[#26A269]/20 text-[#1D7A4F] dark:text-[#8FF0A4]'
                            : 'bg-[#FF6EA0] text-white'
                        }`}
                      >
                        {dev.connected ? 'Desconectar' : 'Conectar'}
                      </button>
                    </div>
                  );
                })}
              </div>
            </div>
          </SwipeableBottomSheet>
        )}

        {/* ================================================================== */}
        {/* MODAL: PAIR NEW DEVICE (+ / QR CODE)                               */}
        {/* ================================================================== */}
        {showPairModal && (
          <SwipeableBottomSheet
            maxHeightClass="max-h-[85%]"
            onClose={() => setShowPairModal(false)}
          >
            <div data-sheet-scroll className="px-5 pt-2 pb-5 overflow-y-auto no-scrollbar overscroll-contain space-y-4">
              <div className="flex items-center justify-between touch-none">
                <div>
                  <h3 className="text-[16px] font-bold">Parear Novo Dispositivo</h3>
                  <p className="text-[12px] text-[#64748B] dark:text-[#9CA3AF]">
                    Rede local: {activeDevice.wifiName}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setShowPairModal(false)}
                  className="h-8 w-8 rounded-full bg-[#EFEFEF] dark:bg-[#363636] flex items-center justify-center"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-4 flex flex-col items-center text-center">
                <StylizedQRCode active />
                <p className="mt-3 text-[12px] text-[#64748B] dark:text-[#9CA3AF]">
                  Escaneie no ModuDock Desktop ou informe o PIN:
                </p>
                <span className="mt-1 font-mono text-[16px] font-bold tracking-widest text-[#FF6EA0]">
                  849-210
                </span>
              </div>

              <div className="space-y-2">
                <p className="text-[12px] font-semibold text-[#64748B] dark:text-[#9CA3AF]">
                  Encontrados na rede local
                </p>
                <div className="rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] divide-y divide-[#F1F5F9] dark:divide-[#3B3B3B] overflow-hidden">
                  {pairingDevices.map((pd) => (
                    <div key={pd.id} className="flex items-center justify-between gap-3 px-4 py-3">
                      <div className="min-w-0">
                        <p className="text-[13.5px] font-semibold truncate">{pd.name}</p>
                        <p className="text-[11.5px] font-mono text-[#64748B] dark:text-[#9CA3AF]">
                          {pd.ip}
                        </p>
                      </div>
                      <button
                        type="button"
                        disabled={pd.paired}
                        onClick={() => handlePairNewDevice(pd)}
                        className={`rounded-full px-3.5 py-1.5 text-[12px] font-semibold shrink-0 transition-colors ${
                          pd.paired
                            ? 'bg-[#EAF9F1] dark:bg-[#26A269]/20 text-[#1D7A4F] dark:text-[#8FF0A4]'
                            : 'bg-[#FF6EA0] text-white'
                        }`}
                      >
                        {pd.paired ? 'Pareado' : 'Parear'}
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </SwipeableBottomSheet>
        )}

        {/* ================================================================== */}
        {/* MODAL: QUICK SEND (CENTRAL BUTTON & "ENVIAR AGORA")                */}
        {/* ================================================================== */}
        {showQuickSendModal && (
          <SwipeableBottomSheet onClose={() => setShowQuickSendModal(false)}>
            <div data-sheet-scroll className="px-5 pt-2 pb-5 overflow-y-auto no-scrollbar overscroll-contain space-y-4">
              <div className="flex items-center justify-between touch-none">
                <div>
                  <h3 className="text-[16px] font-bold">Envio Rápido</h3>
                  <p className="text-[12px] text-[#64748B] dark:text-[#9CA3AF]">
                    Destino: <span className="font-semibold">{activeDevice.name}</span>
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setShowQuickSendModal(false)}
                  className="h-8 w-8 rounded-full bg-[#EFEFEF] dark:bg-[#363636] flex items-center justify-center"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              {!activeDevice.connected && (
                <div className="rounded-xl bg-[#FFF4E8] dark:bg-[#E66100]/20 border border-[#FCE2C4] dark:border-[#E66100]/30 px-3.5 py-2.5 flex items-center justify-between gap-2 text-[12px]">
                  <span className="text-[#B54B00] dark:text-[#FFBE6F] font-medium">
                    {activeDevice.name} está desconectado.
                  </span>
                  <button
                    type="button"
                    onClick={() => setActiveDeviceIndex(0)}
                    className="font-bold text-[#D93870] dark:text-[#FF8BB3] shrink-0"
                  >
                    Usar Desktop
                  </button>
                </div>
              )}

              <div className="grid grid-cols-2 gap-1.5 bg-[#EFEFEF] dark:bg-[#323232] p-1 rounded-xl">
                <button
                  type="button"
                  onClick={() => setQuickSendTab('text')}
                  className={`py-2 rounded-lg text-[12.5px] font-semibold transition-colors ${
                    quickSendTab === 'text'
                      ? 'bg-white dark:bg-[#444444] shadow-xs'
                      : 'text-[#64748B] dark:text-[#9CA3AF]'
                  }`}
                >
                  Texto / Link
                </button>
                <button
                  type="button"
                  onClick={() => setQuickSendTab('file')}
                  className={`py-2 rounded-lg text-[12.5px] font-semibold transition-colors ${
                    quickSendTab === 'file'
                      ? 'bg-white dark:bg-[#444444] shadow-xs'
                      : 'text-[#64748B] dark:text-[#9CA3AF]'
                  }`}
                >
                  Arquivo Rápido
                </button>
              </div>

              {quickSendTab === 'text' ? (
                <div className="space-y-3">
                  <textarea
                    rows={3}
                    value={quickSendText}
                    onChange={(e) => setQuickSendText(e.target.value)}
                    placeholder="Cole uma URL, comando de terminal ou nota rápida..."
                    className="w-full rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] p-3.5 text-[13px] focus:outline-none focus:border-[#FF6EA0] resize-none"
                  />
                  <button
                    type="button"
                    disabled={!quickSendText.trim()}
                    onClick={() => {
                      const txt = quickSendText.trim();
                      setClipboardText(txt);
                      setClipboardHistory((prev) =>
                        [txt, ...prev.filter((i) => i !== txt)].slice(0, 3)
                      );
                      addHistory('clipboard', txt, 'Envio rápido de texto');
                      setQuickSendText('');
                      setShowQuickSendModal(false);
                      showToast(`Texto enviado para ${activeDevice.name}`);
                    }}
                    className="w-full py-3 rounded-full bg-[#FF6EA0] disabled:opacity-45 text-white text-[13.5px] font-bold transition-all active:scale-[0.98]"
                  >
                    Enviar para {activeDevice.name}
                  </button>
                </div>
              ) : (
                <div className="space-y-2.5">
                  {[
                    { name: 'Foto_Camera_2026.jpg', size: '3,4 MB', kind: 'file' as const },
                    { name: 'Comprovante_Pix.pdf', size: '540 KB', kind: 'file' as const },
                    { name: 'Plugin_GNOME.zip', size: '6,2 MB', kind: 'folder' as const },
                  ].map((sample) => (
                    <button
                      key={sample.name}
                      type="button"
                      onClick={() => {
                        setShowQuickSendModal(false);
                        setActiveSheet('files');
                        enqueueSimulatedTransfer(sample.name, sample.kind, sample.size);
                      }}
                      className="w-full rounded-2xl bg-white dark:bg-[#303030] border border-[#E2E8F0] dark:border-[#3E3E3E] px-4 py-3 flex items-center justify-between hover:border-[#FF6EA0] transition-colors"
                    >
                      <div className="text-left">
                        <p className="text-[13.5px] font-semibold">{sample.name}</p>
                        <p className="text-[11.5px] text-[#64748B] dark:text-[#9CA3AF]">
                          {sample.size}
                        </p>
                      </div>
                      <span className="rounded-full bg-[#FFF0F5] dark:bg-[#FF6EA0]/20 text-[#D93870] dark:text-[#FF8BB3] px-3 py-1 text-[12px] font-semibold">
                        Enviar
                      </span>
                    </button>
                  ))}
                </div>
              )}
            </div>
          </SwipeableBottomSheet>
        )}
    </div>
  );
}
