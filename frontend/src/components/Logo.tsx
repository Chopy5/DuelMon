export default function Logo({ height = 40, className = '' }: { height?: number; className?: string }) {
  return <img className={`logo ${className}`} src="/logo.png" alt="DuelMon" height={height} style={{ height, width: 'auto' }} />;
}
