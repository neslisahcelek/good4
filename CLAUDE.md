# Good4 Proje Talimatları (Claude)

Bu repoda geliştirme, review ve yayın hazırlığı yaparken aşağıdaki ortak kaynakları esas al:

- Genel mimari, tasarım, marka yazımı (`Good4’u / Good4’un / Good4’a / Good4’da / Good4’dan`) ve KMP/Firebase kuralları: `AGENTS.md` (varsa) ve `.agents/skills/good4-architecture/SKILL.md`
- Tekrarlayan code review hata kalıpları: `docs/REPEATED_REVIEW_PATTERNS.md`
- Code review / commit-push-PR öncesi denetim: `.claude/skills/good4-code-review/SKILL.md` (`.agents/skills/good4-code-review/SKILL.md` tek kaynağına yönlendirir)
- Firebase maliyet, güvenlik ve kural koruma rehberi: `.claude/skills/good4-firebase-guardrails/SKILL.md`

Commit, push veya PR öncesi her zaman `good4-code-review` rehberini uygula; bulguları raporlamadan commit/push yapma.
