// Curio Web App — Primary mobile navigation
// A fresh four-destination dock. No sliding blob or inherited pill treatment.

import React from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { MaterialIcon } from './SharedComponents';

const tabs = [
  { path: '/', label: 'Home', icon: 'home', id: 'home' },
  { path: '/browse', label: 'Explore', icon: 'explore', id: 'explore' },
  { path: '/spin', label: 'Shuffle', icon: 'shuffle', id: 'shuffle' },
  { path: '/profile', label: 'Account', icon: 'person', id: 'account' },
];

const BottomNav: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();

  const isActive = (path: string) => {
    if (path === '/') return location.pathname === '/' || location.pathname === '/home';
    if (path === '/profile') return location.pathname === '/profile' || location.pathname.startsWith('/profile/');
    return location.pathname === path || location.pathname.startsWith(path + '/');
  };

  return (
    <nav className="curio-bottom-nav-v2" aria-label="Primary navigation">
      <div className="curio-bottom-nav-v2-inner">
        {tabs.map(tab => {
          const active = isActive(tab.path);
          return (
            <button
              key={tab.path}
              type="button"
              data-destination={tab.id}
              className={active ? 'is-active' : ''}
              onClick={() => navigate(tab.path)}
              aria-current={active ? 'page' : undefined}
              aria-label={tab.label}
            >
              <span className="curio-bottom-nav-v2-icon">
                <MaterialIcon name={tab.icon} size={23} filled={active} />
              </span>
              <span className="curio-bottom-nav-v2-label">{tab.label}</span>
            </button>
          );
        })}
      </div>
    </nav>
  );
};

export default BottomNav;
