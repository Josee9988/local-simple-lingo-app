/**
 * What the invented learner of the demo has in their list. Every row says the same thing in the six languages of the interface, so
 * whatever the visitor speaks, the translations are in their language. Written for the demo: nobody's real notes.
 */
export type Speaks = 'es' | 'en' | 'it' | 'fr' | 'de' | 'pt';
export type Text = Record<Speaks, string>;
/** The languages the demo studies: they need content of their own. */
export type Studies = 'es' | 'en' | 'it';

const row = (es: string, en: string, it: string, fr: string, de: string, pt: string): Text => ({es, en, it, fr, de, pt});

export type Theme = 'travel' | 'food' | 'work';
export const TAGS: Record<Theme, Text> = {
    travel: row('viajes', 'travel', 'viaggi', 'voyages', 'reisen', 'viagens'),
    food: row('comida', 'food', 'cibo', 'nourriture', 'essen', 'comida'),
    work: row('trabajo', 'work', 'lavoro', 'travail', 'arbeit', 'trabalho'),
};

export const WORDS: {text: Text; theme?: Theme}[] = [
    {text: row('la maleta', 'the suitcase', 'la valigia', 'la valise', 'der Koffer', 'a mala'), theme: 'travel'},
    {text: row('el billete', 'the ticket', 'il biglietto', 'le billet', 'die Fahrkarte', 'o bilhete'), theme: 'travel'},
    {text: row('la estación', 'the station', 'la stazione', 'la gare', 'der Bahnhof', 'a estação'), theme: 'travel'},
    {text: row('el retraso', 'the delay', 'il ritardo', 'le retard', 'die Verspätung', 'o atraso'), theme: 'travel'},
    {text: row('perder el tren', 'to miss the train', 'perdere il treno', 'rater le train', 'den Zug verpassen', 'perder o comboio'), theme: 'travel'},
    {text: row('¿Dónde está la salida?', 'Where is the exit?', "Dov'è l'uscita?", 'Où est la sortie ?', 'Wo ist der Ausgang?', 'Onde é a saída?'), theme: 'travel'},
    {text: row('Quisiera reservar una habitación', 'I would like to book a room', 'Vorrei prenotare una camera', 'Je voudrais réserver une chambre', 'Ich möchte ein Zimmer reservieren', 'Queria reservar um quarto'), theme: 'travel'},
    {text: row('el mapa', 'the map', 'la mappa', 'la carte', 'die Karte', 'o mapa'), theme: 'travel'},
    {text: row('la playa', 'the beach', 'la spiaggia', 'la plage', 'der Strand', 'a praia'), theme: 'travel'},
    {text: row('el puente', 'the bridge', 'il ponte', 'le pont', 'die Brücke', 'a ponte'), theme: 'travel'},
    {text: row('la cuenta, por favor', 'the bill, please', 'il conto, per favore', "l'addition, s'il vous plaît", 'die Rechnung, bitte', 'a conta, por favor'), theme: 'food'},
    {text: row('el desayuno', 'breakfast', 'la colazione', 'le petit-déjeuner', 'das Frühstück', 'o pequeno-almoço'), theme: 'food'},
    {text: row('la cuchara', 'the spoon', 'il cucchiaio', 'la cuillère', 'der Löffel', 'a colher'), theme: 'food'},
    {text: row('el queso', 'the cheese', 'il formaggio', 'le fromage', 'der Käse', 'o queijo'), theme: 'food'},
    {text: row('la fresa', 'the strawberry', 'la fragola', 'la fraise', 'die Erdbeere', 'o morango'), theme: 'food'},
    {text: row('Tengo hambre', 'I am hungry', 'Ho fame', "J'ai faim", 'Ich habe Hunger', 'Tenho fome'), theme: 'food'},
    {text: row('Está riquísimo', 'It is delicious', 'È buonissimo', "C'est délicieux", 'Es schmeckt köstlich', 'Está delicioso'), theme: 'food'},
    {text: row('picante', 'spicy', 'piccante', 'épicé', 'scharf', 'picante'), theme: 'food'},
    {text: row('la receta', 'the recipe', 'la ricetta', 'la recette', 'das Rezept', 'a receita'), theme: 'food'},
    {text: row('cocinar', 'to cook', 'cucinare', 'cuisiner', 'kochen', 'cozinhar'), theme: 'food'},
    {text: row('la reunión', 'the meeting', 'la riunione', 'la réunion', 'die Besprechung', 'a reunião'), theme: 'work'},
    {text: row('el jefe', 'the boss', 'il capo', 'le chef', 'der Chef', 'o chefe'), theme: 'work'},
    {text: row('la fecha límite', 'the deadline', 'la scadenza', "la date limite", 'die Frist', 'o prazo'), theme: 'work'},
    {text: row('Estoy de acuerdo', 'I agree', "Sono d'accordo", "Je suis d'accord", 'Ich bin einverstanden', 'Concordo'), theme: 'work'},
    {text: row('¿Puedes repetirlo?', 'Can you say that again?', 'Puoi ripetere?', 'Tu peux répéter ?', 'Kannst du das wiederholen?', 'Podes repetir?'), theme: 'work'},
    {text: row('aplazar', 'to postpone', 'rimandare', 'reporter', 'verschieben', 'adiar'), theme: 'work'},
    {text: row('el sueldo', 'the salary', 'lo stipendio', 'le salaire', 'das Gehalt', 'o salário'), theme: 'work'},
    {text: row('el contrato', 'the contract', 'il contratto', 'le contrat', 'der Vertrag', 'o contrato'), theme: 'work'},
    {text: row('la ventana', 'the window', 'la finestra', 'la fenêtre', 'das Fenster', 'a janela')},
    {text: row('la llave', 'the key', 'la chiave', 'la clé', 'der Schlüssel', 'a chave')},
    {text: row('el espejo', 'the mirror', 'lo specchio', 'le miroir', 'der Spiegel', 'o espelho')},
    {text: row('la manta', 'the blanket', 'la coperta', 'la couverture', 'die Decke', 'o cobertor')},
    {text: row('el vecino', 'the neighbour', 'il vicino', 'le voisin', 'der Nachbar', 'o vizinho')},
    {text: row('la lluvia', 'the rain', 'la pioggia', 'la pluie', 'der Regen', 'a chuva')},
    {text: row('la primavera', 'spring', 'la primavera', 'le printemps', 'der Frühling', 'a primavera')},
    {text: row('Hace frío', 'It is cold', 'Fa freddo', 'Il fait froid', 'Es ist kalt', 'Está frio')},
    {text: row('mucha suerte', 'good luck', 'in bocca al lupo', 'bonne chance', 'viel Glück', 'boa sorte')},
    {text: row('Me da igual', "I don't mind", 'Per me è uguale', "Ça m'est égal", 'Das ist mir egal', 'Tanto me faz')},
    {text: row('de vez en cuando', 'from time to time', 'di tanto in tanto', 'de temps en temps', 'ab und zu', 'de vez em quando')},
    {text: row('por si acaso', 'just in case', 'non si sa mai', 'au cas où', 'für alle Fälle', 'por via das dúvidas')},
    {text: row('¡Que aproveche!', 'Enjoy your meal!', 'Buon appetito!', 'Bon appétit !', 'Guten Appetit!', 'Bom apetite!')},
    {text: row('sin embargo', 'however', 'tuttavia', 'cependant', 'jedoch', 'no entanto')},
    {text: row('aunque', 'although', 'anche se', 'bien que', 'obwohl', 'embora')},
    {text: row('mientras', 'while', 'mentre', 'pendant que', 'während', 'enquanto')},
    {text: row('despertarse', 'to wake up', 'svegliarsi', 'se réveiller', 'aufwachen', 'acordar')},
    {text: row('olvidar', 'to forget', 'dimenticare', 'oublier', 'vergessen', 'esquecer')},
    {text: row('recordar', 'to remember', 'ricordare', 'se souvenir', 'sich erinnern', 'lembrar-se')},
    {text: row('elegir', 'to choose', 'scegliere', 'choisir', 'wählen', 'escolher')},
    {text: row('intentar', 'to try', 'provare', 'essayer', 'versuchen', 'tentar')},
    {text: row('subir', 'to go up', 'salire', 'monter', 'hinaufgehen', 'subir')},
    {text: row('cansado', 'tired', 'stanco', 'fatigué', 'müde', 'cansado')},
    {text: row('barato', 'cheap', 'economico', 'bon marché', 'günstig', 'barato')},
    {text: row('orgulloso', 'proud', 'orgoglioso', 'fier', 'stolz', 'orgulhoso')},
    {text: row('tímido', 'shy', 'timido', 'timide', 'schüchtern', 'tímido')},
    {text: row('¿Cuánto tiempo llevas aquí?', 'How long have you been here?', 'Da quanto tempo sei qui?', 'Depuis quand es-tu là ?', 'Wie lange bist du schon hier?', 'Há quanto tempo estás aqui?')},
    {text: row('Te echo de menos', 'I miss you', 'Mi manchi', 'Tu me manques', 'Ich vermisse dich', 'Tenho saudades tuas')},
    {text: row('No me lo creo', "I can't believe it", 'Non ci credo', "Je n'y crois pas", 'Ich glaube es nicht', 'Não acredito')},
    {text: row('a propósito', 'on purpose', 'apposta', 'exprès', 'absichtlich', 'de propósito')},
    {text: row('el ruido', 'the noise', 'il rumore', 'le bruit', 'der Lärm', 'o barulho')},
    {text: row('la sonrisa', 'the smile', 'il sorriso', 'le sourire', 'das Lächeln', 'o sorriso')},
    {text: row('el bosque', 'the forest', 'il bosco', 'la forêt', 'der Wald', 'a floresta')},
    {text: row('la mariposa', 'the butterfly', 'la farfalla', 'le papillon', 'der Schmetterling', 'a borboleta')},
    {text: row('el bolsillo', 'the pocket', 'la tasca', 'la poche', 'die Tasche', 'o bolso')},
    {text: row('la pregunta', 'the question', 'la domanda', 'la question', 'die Frage', 'a pergunta')},
];

/** Sentences with a gap to fill in, in the language studied; the translation goes along as a hint. */
export const GAPS: {front: Record<Studies, string>; text: Text}[] = [
    {
        front: {es: 'El gato {{bebe}} leche', en: 'The cat {{drinks}} milk', it: 'Il gatto {{beve}} il latte'},
        text: row('El gato bebe leche', 'The cat drinks milk', 'Il gatto beve il latte', 'Le chat boit du lait', 'Die Katze trinkt Milch', 'O gato bebe leite'),
    },
    {
        front: {es: 'Ayer {{fuimos}} al cine', en: 'Yesterday we {{went}} to the cinema', it: 'Ieri siamo {{andati}} al cinema'},
        text: row('Ayer fuimos al cine', 'Yesterday we went to the cinema', 'Ieri siamo andati al cinema', 'Hier, nous sommes allés au cinéma', 'Gestern sind wir ins Kino gegangen', 'Ontem fomos ao cinema'),
    },
    {
        front: {es: 'Si {{tuviera}} tiempo, viajaría más', en: 'If I {{had}} time, I would travel more', it: 'Se {{avessi}} tempo, viaggerei di più'},
        text: row('Si tuviera tiempo, viajaría más', 'If I had time, I would travel more', 'Se avessi tempo, viaggerei di più', "Si j'avais le temps, je voyagerais plus", 'Wenn ich Zeit hätte, würde ich mehr reisen', 'Se tivesse tempo, viajaria mais'),
    },
    {
        front: {es: 'Llevo dos años {{viviendo}} aquí', en: 'I have been {{living}} here for two years', it: '{{Vivo}} qui da due anni'},
        text: row('Llevo dos años viviendo aquí', 'I have been living here for two years', 'Vivo qui da due anni', "J'habite ici depuis deux ans", 'Ich wohne seit zwei Jahren hier', 'Vivo aqui há dois anos'),
    },
];

/** Longer texts, read and graded with "yes, half, no". */
export const NOTES: {front: Record<Studies, string>; text: Text}[] = [
    {
        front: {
            es: 'Los domingos me gusta levantarme tarde, desayunar con calma y salir a pasear por el barrio antes de comer.',
            en: 'On Sundays I like to get up late, have a slow breakfast and go for a walk around the neighbourhood before lunch.',
            it: 'La domenica mi piace alzarmi tardi, fare colazione con calma e passeggiare nel quartiere prima di pranzo.',
        },
        text: row('Los domingos me gusta levantarme tarde, desayunar con calma y salir a pasear por el barrio antes de comer.',
            'On Sundays I like to get up late, have a slow breakfast and go for a walk around the neighbourhood before lunch.',
            'La domenica mi piace alzarmi tardi, fare colazione con calma e passeggiare nel quartiere prima di pranzo.',
            "Le dimanche, j'aime me lever tard, prendre mon petit-déjeuner tranquillement et me promener dans le quartier avant le déjeuner.",
            'Sonntags stehe ich gern spät auf, frühstücke in Ruhe und gehe vor dem Mittagessen im Viertel spazieren.',
            'Aos domingos gosto de me levantar tarde, tomar o pequeno-almoço com calma e passear pelo bairro antes do almoço.'),
    },
    {
        front: {
            es: 'Perdone, creo que hay un error en la cuenta: no hemos pedido postre y aparece dos veces.',
            en: 'Excuse me, I think there is a mistake in the bill: we did not order dessert and it is there twice.',
            it: 'Scusi, credo che ci sia un errore nel conto: non abbiamo ordinato il dolce e compare due volte.',
        },
        text: row('Perdone, creo que hay un error en la cuenta: no hemos pedido postre y aparece dos veces.',
            'Excuse me, I think there is a mistake in the bill: we did not order dessert and it is there twice.',
            'Scusi, credo che ci sia un errore nel conto: non abbiamo ordinato il dolce e compare due volte.',
            "Excusez-moi, je crois qu'il y a une erreur dans l'addition : nous n'avons pas commandé de dessert et il y figure deux fois.",
            'Entschuldigung, ich glaube, die Rechnung stimmt nicht: Wir haben keinen Nachtisch bestellt, und er steht zweimal darauf.',
            'Desculpe, acho que há um erro na conta: não pedimos sobremesa e aparece duas vezes.'),
    },
    {
        front: {
            es: 'Si el tren llega con más de una hora de retraso, puedes pedir que te devuelvan parte del dinero.',
            en: 'If the train is more than an hour late, you can ask for part of your money back.',
            it: 'Se il treno arriva con più di un’ora di ritardo, puoi chiedere il rimborso di una parte del biglietto.',
        },
        text: row('Si el tren llega con más de una hora de retraso, puedes pedir que te devuelvan parte del dinero.',
            'If the train is more than an hour late, you can ask for part of your money back.',
            'Se il treno arriva con più di un’ora di ritardo, puoi chiedere il rimborso di una parte del biglietto.',
            "Si le train a plus d'une heure de retard, tu peux demander le remboursement d'une partie du billet.",
            'Wenn der Zug mehr als eine Stunde Verspätung hat, kannst du einen Teil des Geldes zurückverlangen.',
            'Se o comboio chegar com mais de uma hora de atraso, podes pedir o reembolso de parte do dinheiro.'),
    },
    {
        front: {
            es: 'Me encantaría ir, pero ya había quedado con mis padres. ¿Lo dejamos para la semana que viene?',
            en: 'I would love to come, but I had already arranged to see my parents. Shall we leave it for next week?',
            it: 'Mi piacerebbe molto venire, ma avevo già un impegno con i miei. Facciamo la settimana prossima?',
        },
        text: row('Me encantaría ir, pero ya había quedado con mis padres. ¿Lo dejamos para la semana que viene?',
            'I would love to come, but I had already arranged to see my parents. Shall we leave it for next week?',
            'Mi piacerebbe molto venire, ma avevo già un impegno con i miei. Facciamo la settimana prossima?',
            "J'adorerais venir, mais j'avais déjà prévu de voir mes parents. On remet ça à la semaine prochaine ?",
            'Ich würde sehr gern kommen, aber ich war schon mit meinen Eltern verabredet. Verschieben wir es auf nächste Woche?',
            'Adorava ir, mas já tinha combinado com os meus pais. Deixamos para a semana que vem?'),
    },
];

/** The pictures that ship with the landing: they exist for whoever studies English and for whoever studies Spanish. */
export const PICTURES: {name: string; title: {es: string; en: string}; text: Text}[] = [
    {name: 'fruit', title: {es: 'La fruta', en: 'Fruit'}, text: row('La fruta', 'Fruit', 'La frutta', 'Les fruits', 'Obst', 'A fruta')},
    {name: 'verb', title: {es: 'ir', en: 'to go'}, text: row('El verbo «ir»', 'The verb “to go”', 'Il verbo «andare»', 'Le verbe « aller »', 'Das Verb „gehen“', 'O verbo «ir»')},
    {name: 'idioms', title: {es: 'Modismos con animales', en: 'Idioms with animals'}, text: row('Modismos con animales', 'Idioms with animals', 'Modi di dire con gli animali', 'Expressions avec des animaux', 'Redewendungen mit Tieren', 'Expressões com animais')},
    {name: 'past', title: {es: '¿Indefinido o imperfecto?', en: 'Past simple or present perfect?'}, text: row('Cuándo se usa cada pasado', 'When to use each past tense', 'Quando si usa ogni passato', 'Quand utiliser chaque passé', 'Wann man welche Vergangenheit benutzt', 'Quando se usa cada passado')},
];

/** Some of the packs the real app brings (their names, sizes and first words): in the demo they can be seen, not added. */
export const PACKS: {id: string; language: Studies; entries: number; added: number; title: {es: string; en: string}; examples: string[]}[] = [
    {id: 'en-a2-travel-city', language: 'en', entries: 42, added: 42, title: {es: 'Inglés A2: viajes y ciudad', en: 'English A2: travel and the city'}, examples: ['trip', 'suitcase', 'ticket']},
    {id: 'en-a2-routine-health', language: 'en', entries: 40, added: 12, title: {es: 'Inglés A2: rutina diaria y salud', en: 'English A2: daily routine and health'}, examples: ['to wake up', 'to get up', 'to have a shower']},
    {id: 'it-a2-viaggi', language: 'it', entries: 41, added: 41, title: {es: 'Italiano A2: Viajes y transporte', en: 'Italian A2: Travel and transport'}, examples: ['il viaggio', 'la valigia', 'il biglietto']},
    {id: 'it-a2-citta', language: 'it', entries: 40, added: 0, title: {es: 'Italiano A2: La ciudad y las compras', en: 'Italian A2: The city and shopping'}, examples: ['la città', 'il centro', 'la piazza']},
    {id: 'it-a2-corpo', language: 'it', entries: 38, added: 0, title: {es: 'Italiano A2: Cuerpo y salud', en: 'Italian A2: Body and health'}, examples: ['il corpo', 'la testa', 'il viso']},
    {id: 'it-a2-frasi', language: 'it', entries: 39, added: 0, title: {es: 'Italiano A2: Frases para el día a día', en: 'Italian A2: Everyday phrases'}, examples: ['mi piace', 'non mi piace', 'mi piacerebbe…']},
    {id: 'it-a2-routine', language: 'it', entries: 38, added: 0, title: {es: 'Italiano A2: Rutina diaria y tiempo libre', en: 'Italian A2: Daily routine and free time'}, examples: ['svegliarsi', 'alzarsi', 'lavarsi']},
    {id: 'it-a2-tempo', language: 'it', entries: 38, added: 0, title: {es: 'Italiano A2: Tiempo, clima y cuándo', en: 'Italian A2: Weather, seasons and time'}, examples: ['il tempo', 'il sole', 'la pioggia']},
];
