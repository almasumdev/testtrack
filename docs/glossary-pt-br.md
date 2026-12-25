# Brazilian Portuguese glossary

For the Play listing, app strings, emails and notifications in pt-BR. Checked 25 December 2026.
Goal: text a Brazilian indie Android developer could have written, not a translation of the English.

Sources: [store/listing/pt-br.md](../store/listing/pt-br.md), Play Console Help in pt-BR
([testing requirements](https://support.google.com/googleplay/android-developer/answer/14151465?hl=pt-BR),
[set up a test](https://support.google.com/googleplay/android-developer/answer/9845334?hl=pt-BR)) and the
pt-BR strings of Android Settings and System UI. Rows marked "our choice" are a judgment, and are the ones
to show a native speaker first.

## Terms

| English | Use | Avoid, and why | Source |
|---|---|---|---|
| closed test, closed testing | teste fechado | "closed testing" (devs say it, but Play Console is translated) | Play Help, listing |
| closed track | faixa de teste fechado | "trilha" | Play Help |
| tester | testador, testadores | "tester" | Play Help, listing |
| testers group | grupo de testadores | "grupo de teste" for the Google Group | listing |
| opt in | entrar no teste; "inscritos" for the count | "optar por participar" | Play Help, listing |
| 14 days in a row | 14 dias seguidos | "14 dias consecutivos" (formal) | listing |
| production access | acesso à produção; "pedir acesso à produção" | "aplicar para produção" | Play Console Help says both "acesso de produção" and "acesso à produção" |
| app | o app | "aplicativo" in short places | listing |
| developer | desenvolvedor; "dev" in casual lines | | listing |
| phone | celular | "telefone" | our choice |
| crew | equipe, always the members | "turma", "tripulação" | listing |
| team (TestTrack) | a moderação do TestTrack; "a moderação" when short. "o suporte" only where the English says support | "time" and "equipe": both mean team in Brazil, so a reader takes them for the crew | our choice |
| seat | vaga | "assento" | listing |
| take a seat | pegar uma vaga; button "Pegar vaga" | "ocupar assento" | our choice |
| lobby | Lobby (online games made the word common) | "saguão" | our choice |
| crew fills, crew is full | encher, "enchendo"; "a equipe lotou", "lotada" | "Lotar" alone as a title | listing, our choice |
| an app is in, checked in | confirmado | "dentro", "check-in" | our choice |
| run (the 14 days) | rodada | "corrida", "execução"; never "rodada" for one night's round: say "os testes" | listing |
| tab Run | Rodada | | our choice |
| tab Record | Histórico | "Recorde" (best score), "Registro" | our choice |
| volunteer | voluntário | | listing |
| private tester | testador privado | "testador particular" | listing |
| tix | tix (masculine, no plural s) | "créditos", "moedas" | product name |
| Circle | Circle (o Circle) | "Círculo" | product name |
| feedback | feedback | "comentários" | listing |
| private feedback (on Play) | feedback privado; on the phone "Feedback privado para o desenvolvedor", button "Envie feedback" | "feedback particular" (Play Console Help only, testers do not see it) | [Play Help](https://support.google.com/googleplay/answer/7003180?hl=pt-BR) |
| review (on Play) | avaliação; button to change one: "Editar avaliação" | "revisão" | [Play Help](https://support.google.com/googleplay/answer/4346705?hl=pt-BR) |
| review (by the team) | analisar | "revisar" | our choice |
| approve / refuse | aprovar / recusar | "rejeitar" | our choice |
| dispute, appeal | contestação; contestar | "apelação" (court) | listing |
| report | reportar; noun "relato" | "denunciar" (abuse), except for abuse in chat | our choice |
| warning | aviso | "advertência" | listing |
| miss, missed day | dia perdido; "perder o dia" | "falta" (reads as "missing": "Falta 1 app") and "levar falta" (school) | listing |
| let off (a night) | perdoado; "a moderação perdoou esse dia" | "abonado" (HR word) | our choice |
| sent back (an app) | devolvido | "retornado" | listing |
| taken out | retirado; button "Tirar" | "tirado" | our choice |
| held (tix) | retido: "seus 15 tix ficam retidos" | "retido de você" | our choice, as payment apps say it |
| accepts itself | é aceito automaticamente | "aceito sozinho" | our choice |
| slot goes back | a vaga foi liberada | "a vaga voltou" | our choice |
| My reviews (tab) | Meus testes | "Avaliando" (the tab also holds finished ones) | our choice |
| skip (an app in an Open all round, an intro page) | pular ("app pulado") | | |
| day, night | dia for counting, "hoje" for tonight; "noite" only for the evening reminder | "14 noites" (sounds like a hotel) | our choice |
| Open all | Abrir todos | | our choice |
| open an app | abrir o app | | |
| install / uninstall | instalar / desinstalar | | Android |
| screenshot (of Google Play, for a review) | print; "enviar o print" | "captura de tela", "comprovante" (a bank receipt) | our choice |
| picture (of an app in the night's testing) | foto; "foto manual" when picked by hand | "print" | listing |
| picture (in chat, of feedback) | imagem | | our choice |
| usage access | acesso ao uso | "permissão de uso" | Android Settings |
| draw over other apps | sobrepor a outros apps | | Android Settings |
| share screen | compartilhar tela; "Compartilhar a tela inteira" | "transmitir" | Android System UI |
| join group (button) | Participar do grupo | "Entrar no grupo" when quoting Google | [Groups Help](https://support.google.com/groups/answer/1067205?hl=pt-BR) |
| App access (Play Console) | Detalhes de login | "Acesso ao app" (the old name) | [Play Console Help](https://support.google.com/googleplay/android-developer/answer/9859455?hl=pt-BR) |
| Testers tab, Google Groups, Device catalog | guia Testadores, Grupos do Google, Catálogo de dispositivos | "aba" for Google's tab | Play Console Help |
| sign in | entrar; noun "login" | "fazer o sign-in" | listing |
| settings | configurações | "ajustes" (iPhone) | Android |
| notification | notificação | | Android |

## Voice

- **Address:** always "você". Drop it when it is clear.
- **Tone:** relaxed but correct. "Dá para", "a gente" at most in a casual line, "p/" never. No slang like "tá", "pra" only in notifications if it must be short.
- **Buttons:** infinitive verb, one to three words, no full stop: "Pegar vaga", "Abrir todos", "Tentar de novo".
- **Errors:** what happened, then what to do. "Não foi possível..." or "Não deu para..."; we use "Não deu para" in body text and "Falha ao" never.
- **Numbers:** dot for thousands, comma for decimals, no space before %. 24 hour clock as the phone says.
- **Gender:** no "(a)". Speak about the seat or the thing, not the person: "Você tem vaga de voluntário", "Você recebeu um convite". No o/a or do/da before an app or a person name. Crew names take the feminine: "na Equipe 07".
- **Plurals:** "one" also covers 0, so keep the number in it; "many" repeats "other".
- **Length:** no em dashes. Two short sentences, or a comma.
