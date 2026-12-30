import {useApp} from '../context/AppContext';
import type {PackInfo} from '../lib/types';

/**
 * The starter packs for the learner's current level, one list per language. They are added by themselves (see Settings to
 * hide them); this is where to see what each one holds, and to add one by hand if its entries were deleted.
 */
export function PackLibrary({packs, onAdd, onVisible}: {packs: PackInfo[]; onAdd: (pack: PackInfo) => void; onVisible: (pack: PackInfo, visible: boolean) => void}) {
    const {t, languageName} = useApp();
    const languages = [...new Set(packs.map((p) => p.language))];

    return (
        <div id="pack-list" className="pack-library">
            {languages.map((language) => {
                const mine = packs.filter((p) => p.language === language);
                const level = mine[0].level;
                const words = mine.reduce((sum, p) => sum + p.entries, 0);
                return (
                    <section key={language} className="pack-language" data-language={language} aria-label={languageName(language)}>
                        <h3 className="pack-language-title">
                            <span>{languageName(language)}</span>
                            <span className="pack-badge">{t(`level.${level}`)}</span>
                            <span className="muted small pack-level-count">{`${t('packs.groupCount', mine.length)} · ${t('packs.count', words)}`}</span>
                        </h3>
                        <ul className="pack-list">
                            {mine.map((pack) => <PackRow key={pack.id} pack={pack} onAdd={onAdd} onVisible={onVisible}/>)}
                        </ul>
                    </section>
                );
            })}
        </div>
    );
}

function PackRow({pack, onAdd, onVisible}: {pack: PackInfo; onAdd: (pack: PackInfo) => void; onVisible: (pack: PackInfo, visible: boolean) => void}) {
    const {t} = useApp();
    const complete = pack.alreadyAdded >= pack.entries;
    return (
        <li className={`pack${pack.visible ? '' : ' hidden-pack'}`} data-pack={pack.id} data-visible={pack.visible}>
            <div>
                <strong>{pack.title}</strong>
                <div className="muted small">
                    {t('packs.count', pack.entries)}
                    {pack.alreadyAdded > 0 && !complete ? ` · ${t('packs.already', pack.alreadyAdded)}` : ''}
                    {pack.visible ? '' : ` · ${t('packs.hiddenState')}`}
                </div>
                {pack.examples.length > 0 && <div className="pack-examples small">{`${pack.examples.join(' · ')} …`}</div>}
            </div>
            <div className="pack-actions">
                {pack.visible && (complete
                    ? <span className="chip good pack-done">{t('packs.inList')}</span>
                    : <button type="button" className="btn" onClick={() => onAdd(pack)}>{t('packs.add')}</button>)}
                <button type="button" className={`btn ${pack.visible ? 'btn-ghost' : ''} pack-visibility`} aria-pressed={!pack.visible}
                        onClick={() => onVisible(pack, !pack.visible)}>
                    {pack.visible ? t('packs.hide') : t('packs.show')}
                </button>
            </div>
        </li>
    );
}
