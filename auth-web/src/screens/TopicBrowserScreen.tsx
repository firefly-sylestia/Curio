import React, { useEffect, useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useTheme, getBackgroundColor } from '../theme/ThemeContext';
import { ALL_CATEGORIES } from '../data/categories';
import { loadTopicsForCategory } from '../data/topics';
import { MaterialIcon } from '../components/SharedComponents';
import { ScreenEntrance } from '../animations';
import type { CurioTopic, CurioCategory } from '../types';

type CatalogLane = { category: CurioCategory; topics: CurioTopic[] };
type TopicRow = { topic: CurioTopic; category: CurioCategory };

const PAGE_SIZE = 18;
const ACCENT = '#416F61';
const FAMILY_NAMES: Record<string, string> = {
  MUSIC: 'Music', MOVIES: 'Film & TV', BOOKS: 'Books & ideas', VISUAL_ART: 'Visual art',
  SCIENCE: 'Science & nature', ANIME_COMICS: 'Anime & comics', GAMES: 'Games',
  MYTHOLOGY: 'Mythology', SPORTS: 'Sports', FOOD: 'Food', INTERNET: 'Internet culture',
  WILDCARD: 'Wildcard',
};
const MOOD_NAMES: Record<string, string> = {
  MUSIC: 'Sound & music', MOVIES: 'Film & screen', BOOKS: 'Words & ideas', VISUAL_ART: 'Visual arts',
  SCIENCE: 'Science & nature', ANIME_COMICS: 'Anime & comics', GAMES: 'Games',
  MYTHOLOGY: 'Mythology', SPORTS: 'Sports', FOOD: 'Food', INTERNET: 'Internet culture', WILDCARD: 'Wildcard',
};

export const TopicBrowserScreen: React.FC = () => {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const moodFamily = searchParams.get('mood');
  const { isDark, isAmoled } = useTheme();
  const [query, setQuery] = useState('');
  const [selectedCat, setSelectedCat] = useState<string | null>(null);
  const [sortMode, setSortMode] = useState<'curated' | 'az' | 'za'>('curated');
  const [page, setPage] = useState(1);
  const [catalog, setCatalog] = useState<CatalogLane[]>([]);
  const [loading, setLoading] = useState(true);
  const [mobileFiltersOpen, setMobileFiltersOpen] = useState(false);

  useEffect(() => {
    let active = true;
    const ready = ALL_CATEGORIES.filter(category => category.isReady && !category.isHidden);
    Promise.all(ready.map(async category => ({ category, topics: await loadTopicsForCategory(category.id) })))
      .then(results => { if (active) { setCatalog(results); setLoading(false); } })
      .catch(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, []);

  useEffect(() => { setPage(1); }, [query, selectedCat, sortMode, moodFamily]);

  const visibleCatalog = useMemo(
    () => moodFamily ? catalog.filter(lane => lane.category.family === moodFamily) : catalog,
    [catalog, moodFamily],
  );
  const moodTitle = moodFamily ? MOOD_NAMES[moodFamily] || 'Explore' : null;
  const totalTopics = visibleCatalog.reduce((sum, lane) => sum + lane.topics.length, 0);
  const filtered = useMemo<TopicRow[]>(() => {
    const needle = query.trim().toLocaleLowerCase();
    const lanes = selectedCat ? visibleCatalog.filter(lane => lane.category.id === selectedCat) : visibleCatalog;
    const rows: TopicRow[] = [];
    lanes.forEach(({ category, topics }) => topics.forEach(topic => {
      const matches = !needle || topic.name.toLocaleLowerCase().includes(needle) ||
        topic.subtype.toLocaleLowerCase().includes(needle) || topic.teaser.toLocaleLowerCase().includes(needle) ||
        topic.aliases.some(alias => alias.toLocaleLowerCase().includes(needle)) ||
        (topic.tags || []).some(tag => tag.toLocaleLowerCase().includes(needle));
      if (matches) rows.push({ topic, category });
    }));
    if (sortMode === 'az') rows.sort((a, b) => a.topic.name.localeCompare(b.topic.name));
    if (sortMode === 'za') rows.sort((a, b) => b.topic.name.localeCompare(a.topic.name));
    return rows;
  }, [visibleCatalog, query, selectedCat, sortMode]);

  const totalPages = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages);
  const pageRows = useMemo(() => filtered.slice((safePage - 1) * PAGE_SIZE, safePage * PAGE_SIZE), [filtered, safePage]);
  const pageNumbers = useMemo(() => {
    const start = Math.max(1, Math.min(safePage - 2, totalPages - 4));
    return Array.from({ length: Math.min(5, totalPages) }, (_, i) => start + i);
  }, [safePage, totalPages]);
  const featured = !query && !selectedCat && sortMode === 'curated' ? filtered[0] : undefined;
  const displayRows = featured && safePage === 1 ? pageRows.filter(row => row.topic.id !== featured.topic.id) : pageRows;
  const resultStart = filtered.length ? (safePage - 1) * PAGE_SIZE + 1 : 0;
  const reset = () => { setQuery(''); setSelectedCat(null); setSortMode('curated'); setPage(1); };
  const chooseCategory = (id: string | null) => { setSelectedCat(id); setPage(1); setMobileFiltersOpen(false); };
  const openTopic = (row: TopicRow) => navigate(`/reveal/${row.category.id.toLowerCase()}/${row.topic.id}`);

  return (
    <div className="curio-explore-v4" style={{ backgroundColor: getBackgroundColor(isDark, isAmoled) }}>
      <ScreenEntrance>
        <div className="curio-explore-v4-inner">
          <header className="curio-explore-v4-hero">
            <div className="curio-explore-v4-hero-copy">
              <div className="curio-explore-v4-kicker"><span /> DISCOVER SOMETHING</div>
              <h1>{moodTitle || 'Explore'}<span>.</span></h1>
              <p>{moodTitle ? `A collection of ${moodTitle.toLowerCase()} to wander through.` : 'A whole world of little rabbit holes.'}</p>
              <div className="curio-explore-v4-counts">
                <div><strong>{loading ? '—' : totalTopics.toLocaleString()}</strong><span>Topics</span></div>
                <i />
                <div><strong>{loading ? '—' : visibleCatalog.length}</strong><span>Categories</span></div>
              </div>
            </div>
            <div className="curio-explore-v4-orbit" aria-hidden="true">
              <div className="curio-explore-v4-orbit-ring ring-one" />
              <div className="curio-explore-v4-orbit-ring ring-two" />
              <div className="curio-explore-v4-orbit-core"><MaterialIcon name="explore" size={46} /></div>
              <span className="orbit-dot dot-a" /><span className="orbit-dot dot-b" /><span className="orbit-dot dot-c" />
            </div>
          </header>

          <div className="curio-explore-v4-search-row">
            <div className="curio-explore-v4-search">
              <MaterialIcon name="search" size={21} />
              <input value={query} onChange={e => setQuery(e.target.value)} placeholder="Search topics, people, ideas…" aria-label="Search topics" />
              {query && <button onClick={() => setQuery('')} aria-label="Clear search"><MaterialIcon name="close" size={18} /></button>}
            </div>
            <button className="curio-explore-v4-filter-toggle" onClick={() => setMobileFiltersOpen(v => !v)} aria-expanded={mobileFiltersOpen}>
              <MaterialIcon name="tune" size={18} /> Filters
              {selectedCat && <span />}
            </button>
          </div>

          <div className="curio-explore-v4-mobile-lanes" aria-label="Categories">
            <button className={!selectedCat ? 'is-active' : ''} onClick={() => chooseCategory(null)}>All</button>
            {visibleCatalog.map(({ category, topics }) => (
              <button key={category.id} className={selectedCat === category.id ? 'is-active' : ''} onClick={() => chooseCategory(category.id)}>
                {category.displayName}<span>{topics.length}</span>
              </button>
            ))}
          </div>

          <div className="curio-explore-v4-layout">
            <aside className={`curio-explore-v4-sidebar ${mobileFiltersOpen ? 'is-open' : ''}`}>
              <div className="curio-explore-v4-sidebar-head">
                <span>Browse</span>
                <button onClick={reset}>Reset</button>
              </div>
              <button className={`curio-explore-v4-all ${!selectedCat ? 'is-active' : ''}`} onClick={() => chooseCategory(null)}>
                <span className="curio-explore-v4-all-icon"><MaterialIcon name="grid_view" size={18} /></span>
                <span>All topics</span><small>{totalTopics.toLocaleString()}</small>
              </button>
              <div className="curio-explore-v4-family-label">CATEGORIES</div>
              <div className="curio-explore-v4-category-list">
                {visibleCatalog.map(({ category, topics }) => (
                  <button key={category.id} onClick={() => chooseCategory(category.id)} className={selectedCat === category.id ? 'is-active' : ''}>
                    <span className="curio-explore-v4-category-icon" style={{ '--category-accent': category.accent } as React.CSSProperties}>
                      <MaterialIcon name={category.iconGlyph} size={17} />
                    </span>
                    <span>{category.displayName}</span><small>{topics.length}</small>
                  </button>
                ))}
              </div>
              <div className="curio-explore-v4-sidebar-foot">
                <MaterialIcon name="auto_awesome" size={17} />
                <span>{FAMILY_NAMES[moodFamily || ''] || 'Follow what catches your eye.'}</span>
              </div>
            </aside>

            <main className="curio-explore-v4-main">
              {featured && (
                <button className="curio-explore-v4-featured" onClick={() => openTopic(featured)} style={{ '--feature-accent': featured.category.accent } as React.CSSProperties}>
                  <div className="curio-explore-v4-featured-art">
                    <div className="featured-art-ring" /><MaterialIcon name={featured.category.iconGlyph} size={66} />
                    <span>{featured.category.displayName}</span>
                  </div>
                  <div className="curio-explore-v4-featured-copy">
                    <div className="curio-explore-v4-featured-label"><span /> A PLACE TO START</div>
                    <h2>{featured.topic.name}</h2>
                    <p>{featured.topic.teaser || featured.topic.subtype}</p>
                    <span className="curio-explore-v4-featured-cta">Open discovery <MaterialIcon name="arrow_forward" size={17} /></span>
                  </div>
                  <MaterialIcon name="north_east" size={20} className="curio-explore-v4-featured-arrow" />
                </button>
              )}

              <div className="curio-explore-v4-results-head">
                <div>
                  <div className="curio-explore-v4-results-kicker">{query ? 'MATCHING YOUR SEARCH' : selectedCat ? 'CATEGORY' : 'THE COLLECTION'}</div>
                  <h2>{selectedCat ? visibleCatalog.find(l => l.category.id === selectedCat)?.category.displayName : query ? 'Search results' : moodTitle || 'All discoveries'}</h2>
                  <p>{loading ? 'Loading topics…' : `${filtered.length.toLocaleString()} results · ${resultStart}–${Math.min(safePage * PAGE_SIZE, filtered.length)} shown`}</p>
                </div>
                <div className="curio-explore-v4-sort">
                  <MaterialIcon name="swap_vert" size={17} />
                  <select value={sortMode} onChange={e => setSortMode(e.target.value as 'curated' | 'az' | 'za')} aria-label="Sort topics">
                    <option value="curated">Curated</option><option value="az">A to Z</option><option value="za">Z to A</option>
                  </select>
                </div>
              </div>

              {loading ? (
                <div className="curio-explore-v4-grid">{Array.from({ length: 9 }, (_, i) => <div key={i} className="curio-explore-v4-skeleton" />)}</div>
              ) : filtered.length === 0 ? (
                <div className="curio-explore-v4-empty">
                  <span><MaterialIcon name="search_off" size={28} /></span>
                  <h3>No discoveries found</h3><p>Try a different search or category.</p>
                  <button onClick={reset}>Clear filters</button>
                </div>
              ) : (
                <div className="curio-explore-v4-grid">
                  {displayRows.map(({ topic, category }, index) => (
                    <button key={topic.id} className="curio-explore-v4-topic" onClick={() => openTopic({ topic, category })} style={{ '--topic-accent': category.accent, animationDelay: `${Math.min(index, 10) * 24}ms` } as React.CSSProperties}>
                      <span className="curio-explore-v4-topic-mark"><MaterialIcon name={category.iconGlyph} size={20} /></span>
                      <span className="curio-explore-v4-topic-body">
                        <span className="curio-explore-v4-topic-category">{category.displayName}{topic.subtype ? ` · ${topic.subtype}` : ''}</span>
                        <strong>{topic.name}</strong>
                        <span className="curio-explore-v4-topic-teaser">{topic.teaser || ' '}</span>
                      </span>
                      <span className="curio-explore-v4-topic-arrow"><MaterialIcon name="arrow_outward" size={17} /></span>
                    </button>
                  ))}
                </div>
              )}

              {!loading && filtered.length > 0 && (
                <nav className="curio-explore-v4-pagination" aria-label="Explore pages">
                  <span>Page <strong>{safePage}</strong> of {totalPages}</span>
                  <div>
                    <button disabled={safePage === 1} onClick={() => { setPage(p => Math.max(1, p - 1)); window.scrollTo({ top: 0, behavior: 'smooth' }); }} aria-label="Previous page"><MaterialIcon name="chevron_left" size={19} /></button>
                    {pageNumbers.map(n => <button key={n} className={safePage === n ? 'is-active' : ''} aria-current={safePage === n ? 'page' : undefined} onClick={() => { setPage(n); window.scrollTo({ top: 0, behavior: 'smooth' }); }}>{n}</button>)}
                    <button disabled={safePage === totalPages} onClick={() => { setPage(p => Math.min(totalPages, p + 1)); window.scrollTo({ top: 0, behavior: 'smooth' }); }} aria-label="Next page"><MaterialIcon name="chevron_right" size={19} /></button>
                  </div>
                </nav>
              )}
            </main>
          </div>
        </div>
      </ScreenEntrance>
    </div>
  );
};

export default TopicBrowserScreen;
