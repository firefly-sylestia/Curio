import React from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { MaterialIcon } from './SharedComponents';
import { useTheme } from '../theme/ThemeContext';

const destinations = [
  { path: '/', label: 'Home', icon: 'home' },
  { path: '/browse', label: 'Explore', icon: 'explore' },
  { path: '/spin', label: 'Shuffle', icon: 'auto_awesome' },
  { path: '/profile', label: 'Account', icon: 'person' },
];

const UniversalHeader: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const { isDark, isAmoled, setDark, setStyle } = useTheme();
  const isActive = (path: string) => path === '/'
    ? location.pathname === '/' || location.pathname === '/home'
    : location.pathname === path || location.pathname.startsWith(path + '/');
  const toggleTheme = () => {
    if (isAmoled) { setStyle('curio'); setDark(false); }
    else setDark(!isDark);
  };

  return (
    <header className="curio-universal-header">
      <div className="curio-universal-header-inner">
        <button type="button" className="curio-brand" onClick={() => navigate('/')} aria-label="Curio home">
          <span className="curio-brand-mark" aria-hidden="true">
            <svg viewBox="0 0 32 32" fill="none">
              <path d="M16 2.8 19.4 12.6 29.2 16l-9.8 3.4L16 29.2l-3.4-9.8L2.8 16l9.8-3.4L16 2.8Z" fill="currentColor" />
              <circle cx="16" cy="16" r="3.1" fill="var(--curio-header-mark-core)" />
            </svg>
          </span>
          <span className="curio-brand-word">curio<span>.</span></span>
        </button>
        <nav className="curio-header-nav" aria-label="Primary navigation">
          {destinations.map(item => {
            const active = isActive(item.path);
            return <button type="button" key={item.path} className={active ? 'is-active' : ''}
              onClick={() => navigate(item.path)} aria-current={active ? 'page' : undefined}>
              <MaterialIcon name={item.icon} size={18} filled={active} /><span>{item.label}</span>
            </button>;
          })}
        </nav>
        <div className="curio-header-actions">
          <span className="curio-header-note">A little more curious.</span>
          <button type="button" className="curio-theme-toggle" onClick={toggleTheme}
            aria-label={isDark ? 'Switch to light theme' : 'Switch to dark theme'}
            title={isDark ? 'Light appearance' : 'Dark appearance'}>
            <MaterialIcon name={isDark ? 'light_mode' : 'dark_mode'} size={19} />
          </button>
        </div>
      </div>
    </header>
  );
};
export default UniversalHeader;
