import {
  Bookmark,
  Camera,
  Cloud,
  Compass,
  Crown,
  Flame,
  FolderOpen,
  Gamepad2,
  Globe,
  Hash,
  Layers,
  MessageCircle,
  Music,
  Package,
  Play,
  Send,
  Settings,
  Shield,
  Sliders,
  Tv,
  Video,
  Wallet,
} from 'lucide-react';
import { AppGlyphKey } from '../types';

interface AppIconProps {
  glyph: AppGlyphKey;
  bg?: string;
  size?: 'xs' | 'sm' | 'md' | 'lg' | 'xl';
  className?: string;
}

const SIZE_CLASSES: Record<NonNullable<AppIconProps['size']>, { box: string; icon: number; radius: string }> = {
  xs: { box: 'w-7 h-7', icon: 14, radius: 'rounded-lg' },
  sm: { box: 'w-9 h-9', icon: 18, radius: 'rounded-[10px]' },
  md: { box: 'w-11 h-11', icon: 21, radius: 'rounded-xl' },
  lg: { box: 'w-13 h-13', icon: 24, radius: 'rounded-[14px]' },
  xl: { box: 'w-16 h-16', icon: 30, radius: 'rounded-2xl' },
};

/** Crisp pre-installed Play Store triangle emblem */
export function PlayStoreMark({ size = 24 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 36 36"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
    >
      <path d="M6.2 4.6C5.7 5.1 5.4 5.9 5.4 6.9V29.1C5.4 30.1 5.7 30.9 6.2 31.4L6.4 31.5L19.1 18.8V18.6V18.4L6.4 4.5L6.2 4.6Z" fill="#0EA5E9" />
      <path d="M23.3 23L19.1 18.8V18.6V18.4L23.3 14.2L23.5 14.3L28.5 17.2C29.9 18 29.9 19.3 28.5 20.1L23.5 22.9L23.3 23Z" fill="#FBBF24" />
      <path d="M23.5 22.9L19.1 18.6L6.2 31.4C6.7 31.9 7.5 32 8.4 31.5L23.5 22.9Z" fill="#EF4444" />
      <path d="M23.5 14.3L8.4 5.7C7.5 5.2 6.7 5.3 6.2 5.8L19.1 18.6L23.5 14.3Z" fill="#10B981" />
    </svg>
  );
}

export function AppIcon({ glyph, bg = '#1F2937', size = 'md', className = '' }: AppIconProps) {
  const cfg = SIZE_CLASSES[size];

  if (glyph === 'playstore') {
    return (
      <div
        className={`${cfg.box} ${cfg.radius} bg-white border border-slate-200/80 shadow-sm flex items-center justify-center shrink-0 ${className}`}
      >
        <PlayStoreMark size={Math.round(cfg.icon * 1.15)} />
      </div>
    );
  }

  const renderGlyph = () => {
    const stroke = 2;
    switch (glyph) {
      case 'files':
        return <FolderOpen size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'browser':
      case 'chrome':
        return <Globe size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'settings':
        return <Settings size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'whatsapp':
        return <MessageCircle size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'telegram':
        return <Send size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'signal':
        return <Shield size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'discord':
        return <Gamepad2 size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'instagram':
        return <Camera size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'tiktok':
        return <Music size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'threads':
        return <Hash size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'reddit':
        return <Compass size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'spotify':
        return <Music size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'youtube':
        return <Play size={cfg.icon} strokeWidth={stroke} className="text-white fill-white/90" />;
      case 'netflix':
        return <Tv size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'capcut':
        return <Video size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'notion':
        return <Layers size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'drive':
        return <Cloud size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'keep':
        return <Bookmark size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'slack':
        return <Hash size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'clash':
        return <Crown size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'freefire':
        return <Flame size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'roblox':
        return <Sliders size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'chess':
        return <Crown size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'paypal':
      case 'wise':
        return <Wallet size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'proton':
        return <Shield size={cfg.icon} strokeWidth={stroke} className="text-white" />;
      case 'custom':
      default:
        return <Package size={cfg.icon} strokeWidth={stroke} className="text-white" />;
    }
  };

  return (
    <div
      style={{ backgroundColor: bg }}
      className={`${cfg.box} ${cfg.radius} shadow-sm flex items-center justify-center shrink-0 ${className}`}
    >
      {renderGlyph()}
    </div>
  );
}
