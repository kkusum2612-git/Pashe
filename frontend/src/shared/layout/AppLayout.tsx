import { useEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import type { User } from '../../auth/api';
import { getWorkspaceNavigation, isQuickAccess, quickAccessLabels } from './navigation';
import type { NavigationItem } from './navigation';
import AppIcon from './AppIcon';
import './app-layout.css';

interface AppLayoutProps {
  user: User;
  activePage: string;
  bn: boolean;
  onToggleLanguage: () => void;
  onSignOut: () => void;
  busy?: boolean;
  offline?: boolean;
  children: ReactNode;
}

export default function AppLayout({
  user, activePage, bn, onToggleLanguage, onSignOut, busy = false, offline = false, children,
}: AppLayoutProps) {
  const [drawerOpen, setDrawerOpen] = useState(false);
  const drawerRef = useRef<HTMLDialogElement>(null);
  const accountMenuRef = useRef<HTMLDetailsElement>(null);
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const selectedPage = activePage === 'blood-center' || activePage === 'blood-requests' ? 'donor' : activePage;
  const items = getWorkspaceNavigation(user);
  const quickItems = items.filter(item => isQuickAccess(item.page));
  const generalItems = items.filter(item => !isQuickAccess(item.page));
  const activeItem = items.find(item => item.page === selectedPage);
  const initial = user.fullName.trim().slice(0, 1).toUpperCase();

  function closeAccountMenu() {
    accountMenuRef.current?.removeAttribute('open');
  }

  function openDrawer() {
    closeAccountMenu();
    const drawer = drawerRef.current;
    if (drawer && !drawer.open) {
      drawer.showModal();
      setDrawerOpen(true);
    }
  }

  function closeDrawer() {
    if (drawerRef.current?.open) {
      drawerRef.current.close();
      setDrawerOpen(false);
    }
  }

  function closeNavigationMenus() {
    closeDrawer();
    closeAccountMenu();
  }

  useEffect(() => {
    if (drawerRef.current?.open) drawerRef.current.close();
    accountMenuRef.current?.removeAttribute('open');
  }, [activePage]);

  useEffect(() => {
    if (!window.matchMedia) return;
    const desktop = window.matchMedia('(min-width: 1024px)');
    function handleResize() {
      if (desktop.matches && drawerRef.current?.open) drawerRef.current.close();
    }
    desktop.addEventListener('change', handleResize);
    return () => desktop.removeEventListener('change', handleResize);
  }, []);

  useEffect(() => {
    function handleOutsideClick(event: MouseEvent) {
      const menu = accountMenuRef.current;
      if (menu?.open && event.target instanceof Node && !menu.contains(event.target)) {
        menu.removeAttribute('open');
      }
    }
    function handleEscape(event: KeyboardEvent) {
      const menu = accountMenuRef.current;
      if (event.key === 'Escape' && menu?.open) {
        menu.removeAttribute('open');
        menu.querySelector('summary')?.focus();
      }
    }
    document.addEventListener('click', handleOutsideClick);
    document.addEventListener('keydown', handleEscape);
    return () => {
      document.removeEventListener('click', handleOutsideClick);
      document.removeEventListener('keydown', handleEscape);
    };
  }, []);

  function brand() {
    return <a className="app-brand" href="#/auth/dashboard" aria-label={t('Pashe dashboard', 'পাশে ড্যাশবোর্ড')}
      onClick={closeNavigationMenus}>
      <span className="app-brand-mark"><AppIcon name="plus" size={22} /></span>
      <span>{t('Pashe', 'পাশে')}</span>
    </a>;
  }

  function emergencyClass(page: string) {
    return page === 'guardian' ? ' app-sos-access' : page === 'health-passport' ? ' app-passport-access' : '';
  }

  function navLink(item: NavigationItem, mobile = false) {
    const active = selectedPage === item.page;
    const label = t(item.en, item.bn);
    return <a key={item.page}
      href={item.href ?? `#/auth/${item.page}`}
      className={`app-nav-link${emergencyClass(item.page)}${active ? ' app-nav-active' : ''}`}
      aria-label={label}
      aria-current={active ? 'page' : undefined}
      onClick={closeNavigationMenus}>
      <span className="app-nav-icon"><AppIcon name={item.page} size={mobile ? 23 : 20} /></span>
      <span>{mobile ? quickAccessLabels[item.page][bn ? 1 : 0] : label}</span>
    </a>;
  }

  function signOut() {
    closeNavigationMenus();
    onSignOut();
  }

  // Share the full, role-filtered navigation between the desktop and drawer.
  function workspaceNavigation() {
    return <>
        <div className="app-navigation">
          <nav aria-label={t('Quick services', 'জরুরি ও দ্রুত সেবা')}>
            {quickItems.map(item => navLink(item))}
          </nav>
          <p className="app-nav-heading">{t('WORKSPACE', 'কর্মক্ষেত্র')}</p>
          <nav aria-label={t('Main navigation', 'প্রধান নেভিগেশন')}>
            {generalItems.map(item => navLink(item))}
          </nav>
        </div>
        <div className="app-sidebar-bottom">
          <button className="app-sign-out" disabled={busy || offline} onClick={signOut}>
            <AppIcon name="logout" />{t('Sign out', 'বের হন')}
          </button>
        </div>
    </>;
  }

  return (
    <div className="auth-shell app-shell" lang={bn ? 'bn' : 'en'}>
      <aside className="app-sidebar">
        <div className="app-sidebar-brand">{brand()}</div>
        {workspaceNavigation()}
      </aside>

      <div className="app-workspace">
        <header className="app-header">
          <div className="app-header-left">
            <div className="app-mobile-brand">
              <button type="button" className="app-drawer-button"
                aria-label={t('Open navigation', 'মেনু খুলুন')}
                aria-expanded={drawerOpen} aria-controls="app-mobile-drawer" aria-haspopup="dialog"
                onClick={openDrawer}>
                <AppIcon name="menu" size={24} />
              </button>
              {brand()}
            </div>
            <div className="app-breadcrumb">
              <span>{t('Workspace', 'কর্মক্ষেত্র')}</span>
              <span aria-hidden="true">/</span>
              <strong>{activeItem ? t(activeItem.en, activeItem.bn) : t('Account', 'অ্যাকাউন্ট')}</strong>
            </div>
          </div>
          <div className="app-header-actions">
            <button className="app-language-button app-desktop-language" type="button" onClick={onToggleLanguage}>
              <AppIcon name="language" size={18} />
              <span>{bn ? 'English' : 'বাংলা'}</span>
            </button>
            <details className="app-account-menu" ref={accountMenuRef}>
              <summary aria-label={t('Account menu', 'অ্যাকাউন্ট মেনু')}>
                <span className="app-profile-avatar">{initial}</span>
                <span className="app-account-name">{user.fullName}</span>
                <AppIcon name="chevron" size={16} />
              </summary>
              <div className="app-account-dropdown">
                <div className="app-account-info">
                  <strong>{user.fullName}</strong><span>{user.email}</span>
                </div>
                {generalItems.filter(item => item.page === 'profile').map(item => (
                  <a key={item.page} href={item.href ?? `#/auth/${item.page}`} onClick={closeAccountMenu}>
                    <AppIcon name={item.page} size={18} />{t(item.en, item.bn)}
                  </a>
                ))}
                <button className="app-mobile-language" type="button" onClick={() => { closeAccountMenu(); onToggleLanguage(); }}>
                  <AppIcon name="language" size={18} />{bn ? 'English' : 'বাংলা'}
                </button>
                <button disabled={busy || offline} onClick={signOut}>
                  <AppIcon name="logout" size={18} />{t('Sign out', 'বের হন')}
                </button>
              </div>
            </details>
          </div>
        </header>
        <main className="app-main">
          <div className="app-content">{children}</div>
        </main>
      </div>

      {quickItems.length > 0 && <nav className="app-mobile-nav" aria-label={t('Quick access', 'দ্রুত সেবা')}>
        {quickItems.map(item => navLink(item, true))}
      </nav>}

      <dialog ref={drawerRef} id="app-mobile-drawer" className="app-drawer"
        aria-label={t('Navigation menu', 'নেভিগেশন মেনু')}
        onClose={() => setDrawerOpen(false)}
        onCancel={event => { event.preventDefault(); closeDrawer(); }}
        onClick={event => { if (event.target === event.currentTarget) closeDrawer(); }}>
        <div className="app-drawer-content">
          <div className="app-drawer-header">
            {brand()}
            <button type="button" className="app-drawer-button"
              aria-label={t('Close navigation', 'মেনু বন্ধ করুন')}
              onClick={closeDrawer}>
              <AppIcon name="close" size={22} />
            </button>
          </div>
          {workspaceNavigation()}
        </div>
      </dialog>
    </div>
  );
}
