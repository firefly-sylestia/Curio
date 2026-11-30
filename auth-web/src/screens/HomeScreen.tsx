// Curio Web App — Home
// A fresh, category-led discovery dashboard. Local activity stays on this device.

import React, { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTheme } from '../theme/ThemeContext';
import { ALL_CATEGORIES } from '../data/categories';
import { getQuestSystem } from '../data/QuestSystem';
import { MaterialIcon } from '../components/SharedComponents';
import { captureRepository } from '../db/database';
import { getShuffleRecents } from '../data/discoveryPersistence';

type RecentItem = {
  id: string;
  name: string;
  categoryId: string;
  subtype: string;
  timestamp: number;
  isShuffle: boolean;
};

const FAMILY_LABELS: Record<string, string> = {
  MUSIC: 'Sound & music',
  MOVIES: 'Film & screen',
  BOOKS: 'Words & ideas',
  VISUAL_ART: 'Visual arts',
  SCIENCE: 'Science & nature',
  ANIME_COMICS: 'Anime & comics',
  GAMES: 'Games',
  MYTHOLOGY: 'Mythology',
  SPORTS: 'Sports',
  FOOD: 'Food',
  INTERNET: 'Internet culture',
  WILDCARD: 'Wildcard',
};

const FAMILY_COLORS: Record<string, string> = {
  MUSIC: '#9B78C8',
  MOVIES: '#D17B73',
  BOOKS: '#BD9258',
  VISUAL_ART: '#D17E9C',
  SCIENCE: '#57977D',
  ANIME_COMICS: '#8B79C5',
  GAMES: '#658BC4',
  MYTHOLOGY: '#C18A50',
  SPORTS: '#559B8B',
  FOOD: '#C77E59',
  INTERNET: '#638FB8',
  WILDCARD: '#B18A48',
};

const HomeScreen: React.FC = () => {
  const navigate = useNavigate();
  const { isDark, isAmoled } = useTheme();
  const [savedCount, setSavedCount] = useState(0);
  const [streak, setStreak] = useState(0);
  const [recents, setRecents] = useState<RecentItem[]>([]);
  const [displayName] = useState(() => localStorage.getItem('curio-display-name') || 'Explorer');
  const dark = isDark || isAmoled;

  const families = useMemo(() => {
    const seen = new Set<string>();
    return ALL_CATEGORIES.filter(category => {
      if (seen.has(category.family)) return false;
      seen.add(category.family);
      return true;
    }).map(category => ({
      id: category.family,
      title: FAMILY_LABELS[category.family] || category.family.replace(/_/g, ' '),
      color: FAMILY_COLORS[category.family] || category.accent,
      icon: category.iconGlyph,
      count: ALL_CATEGORIES.filter(item => item.family === category.family).length,
    }));
  }, []);

  useEffect(() => {
    let mounted = true;
    const load = async () => {
      try {
        const entries = await captureRepository.getAll();
        const captured: RecentItem[] = entries.map(entry => ({
          id: entry.id,
          name: entry.topicName,
          categoryId: entry.categoryId,
          subtype: entry.topicSubtype,
          timestamp: entry.capturedAtMillis,
          isShuffle: false,
        }));
        const shuffled: RecentItem[] = getShuffleRecents().map(item => ({
          id: item.id,
          name: item.name,
          categoryId: item.categoryId,
          subtype: item.subtype,
          timestamp: item.drawnAt,
          isShuffle: true,
        }));
        if (!mounted) return;
        setSavedCount(entries.length);
        setRecents([...captured, ...shuffled]
          .sort((a, b) => b.timestamp - a.timestamp)
          .filter((item, index, all) => all.findIndex(other => other.id === item.id && other.categoryId === item.categoryId) === index)
          .slice(0, 4));
      } catch {
        // Keep the discovery homepage usable when local history is unavailable.
      }
    };
    try {
      setStreak(getQuestSystem().getState().bestStreak || 0);
    } catch {}
    load();
    const refresh = () => {
      const latest: RecentItem[] = getShuffleRecents().map(item => ({
        id: item.id, name: item.name, categoryId: item.categoryId,
        subtype: item.subtype, timestamp: item.drawnAt, isShuffle: true,
      }));
      setRecents(previous => [...previous.filter(item => !item.isShuffle), ...latest]
        .sort((a, b) => b.timestamp - a.timestamp).slice(0, 4));
    };
    window.addEventListener('curio:shuffle-recents-updated', refresh);
    return () => {
      mounted = false;
      window.removeEventListener('curio:shuffle-recents-updated', refresh);
    };
  }, []);

  const chooseRandom = () => {
    const ready = ALL_CATEGORIES.filter(category => category.isReady);
    if (!ready.length) return navigate('/spin');
    const pick = ready[Math.floor(Math.random() * ready.length)];
    navigate(`/spin/${pick.id.toLowerCase()}`);
  };

  const openRecent = (item: RecentItem) => navigate(
    item.isShuffle
      ? `/reveal/${item.categoryId.toLowerCase()}/${encodeURIComponent(item.id)}`
      : `/detail/${item.id}`
  );

  const greeting = (() => {
    const hour = new Date().getHours();
    return hour < 12 ? 'Good morning' : hour < 17 ? 'Good afternoon' : 'Good evening';
  })();

  return (
    <main className={`curio-home-v3 ${dark ? 'is-dark' : 'is-light'}`}>
      <div className="curio-home-v3-inner">
        <section className="curio-home-v3-intro">
          <div className="curio-home-v3-intro-copy">
            <span className="curio-home-v3-kicker"><span /> A SPACE FOR CURIOSITY</span>
            <p className="curio-home-v3-greeting">{greeting}, {displayName}</p>
            <h1>Follow what<br /><span>fascinates you.</span></h1>
            <p className="curio-home-v3-description">A world of ideas, stories and little rabbit holes. Start anywhere.</p>
            <div className="curio-home-v3-actions">
              <button className="curio-home-v3-primary" onClick={() => navigate('/browse')}>
                Explore topics <MaterialIcon name="arrow_forward" size={17} />
              </button>
              <button className="curio-home-v3-secondary" onClick={chooseRandom}>
                <MaterialIcon name="shuffle" size={17} /> Surprise me
              </button>
            </div>
          </div>
          <div className="curio-home-v3-orbit" aria-hidden="true">
            <div className="curio-home-v3-orbit-ring ring-one" />
            <div className="curio-home-v3-orbit-ring ring-two" />
            <span className="orbit-dot dot-one" />
            <span className="orbit-dot dot-two" />
            <span className="orbit-dot dot-three" />
            <div className="curio-home-v3-orbit-core"><MaterialIcon name="auto_awesome" size={42} /></div>
          </div>
        </section>

        <section className="curio-home-v3-stats" aria-label="Your activity">
          <div><strong>{ALL_CATEGORIES.length}</strong><span>Curiosity lanes</span></div>
          <div><strong>{savedCount}</strong><span>Saved notes</span></div>
          <div><strong>{streak}</strong><span>Best streak</span></div>
        </section>

        <section className="curio-home-v3-section">
          <div className="curio-home-v3-section-heading">
            <div><span className="curio-home-v3-overline">FIND YOUR THREAD</span><h2>Explore by mood</h2></div>
            <button onClick={() => navigate('/browse')}>All topics <MaterialIcon name="arrow_forward" size={15} /></button>
          </div>
          <div className="curio-home-v3-family-grid">
            {families.map(family => (
              <button key={family.id} className="curio-home-v3-family" onClick={() => navigate('/browse')}
                style={{ '--family-accent': family.color } as React.CSSProperties}>
                <span className="curio-home-v3-family-icon"><MaterialIcon name={family.icon} size={21} /></span>
                <span className="curio-home-v3-family-copy"><strong>{family.title}</strong><small>{family.count} {family.count === 1 ? 'lane' : 'lanes'}</small></span>
                <MaterialIcon name="arrow_upward" size={15} className="curio-home-v3-family-arrow" />
              </button>
            ))}
          </div>
        </section>

        <section className="curio-home-v3-discover">
          <div className="curio-home-v3-discover-copy">
            <span className="curio-home-v3-overline">NO PLAN NEEDED</span>
            <h2>Let curiosity<br />pick the next thing.</h2>
            <p>One shuffle. One unexpected idea. A new rabbit hole to follow.</p>
            <button onClick={chooseRandom}>Shuffle the deck <MaterialIcon name="arrow_forward" size={16} /></button>
          </div>
          <div className="curio-home-v3-discover-art" aria-hidden="true">
            <span className="discover-spark spark-a">✳</span><span className="discover-spark spark-b">✦</span>
            <div className="discover-card card-back" /><div className="discover-card card-front"><MaterialIcon name="auto_awesome" size={38} /></div>
          </div>
        </section>

        <section className="curio-home-v3-section curio-home-v3-recents">
          <div className="curio-home-v3-section-heading">
            <div><span className="curio-home-v3-overline">PICK UP THE THREAD</span><h2>Recently explored</h2></div>
            <button onClick={() => navigate('/history')}>History <MaterialIcon name="arrow_forward" size={15} /></button>
          </div>
          {recents.length ? (
            <div className="curio-home-v3-recent-list">
              {recents.map(item => {
                const category = ALL_CATEGORIES.find(cat => cat.id === item.categoryId);
                const accent = category?.accent || '#57977D';
                return <button key={`${item.categoryId}-${item.id}`} className="curio-home-v3-recent" onClick={() => openRecent(item)}>
                  <span className="curio-home-v3-recent-icon" style={{ color: accent, background: `${accent}18` }}><MaterialIcon name={category?.iconGlyph || 'auto_awesome'} size={20} /></span>
                  <span className="curio-home-v3-recent-copy"><strong>{item.name}</strong><small>{category?.displayName || item.categoryId} · {item.isShuffle ? 'Discovered' : 'Saved'}</small></span>
                  <MaterialIcon name="chevron_right" size={19} />
                </button>;
              })}
            </div>
          ) : (
            <div className="curio-home-v3-empty">
              <span><MaterialIcon name="explore" size={24} /></span>
              <div><strong>Your next discovery starts here.</strong><p>Explore a category or shuffle the deck to find something unexpected.</p></div>
              <button onClick={() => navigate('/browse')}>Explore</button>
            </div>
          )}
        </section>
        <footer className="curio-home-v3-footer">Stay curious. The world is full of little wonders.</footer>
      </div>
    </main>
  );
};

export default HomeScreen;
