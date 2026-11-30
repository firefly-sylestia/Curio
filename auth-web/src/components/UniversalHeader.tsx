import React from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { MaterialIcon } from './SharedComponents';

const destinations = [
  { path: '/', label: 'Home', icon: 'home' },
  { path: '/browse', label: 'Explore', icon: 'explore' },
  { path: '/spin', label: 'Shuffle', icon: 'auto_awesome' },
  { path: '/profile', label: 'Account', icon: 'person' },
];

const UniversalHeader: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const isActive = (path: string) => path === '/'
    ? location.pathname === '/' || location.pathname === '/home'
    : location.pathname === path || location.pathname.startsWith(path + '/');
  return (
    <header className="curio-universal-header">
      <div className="curio-universal-header-inner">
        <button type="button" className="curio-brand" onClick={() => navigate('/')} aria-label="Curio home">
          <span className="curio-brand-word">Curio<span>.</span></span>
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
      </div>
    </header>
  );
};
export default UniversalHeader;
