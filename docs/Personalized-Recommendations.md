# Allervue Personal AI Recommendations

Allervue ranks suggestions locally for the signed-in Jellyfin account.

## Signals
- Recently watched movies and series, with newer watches weighted more strongly.
- Repeat plays, favorites, genres, tags, directors, cast, studios, and production countries.
- The viewer's selected current mood.

## Mood choices
Surprise me, Feel-good, Action, Thriller, Romance, Mind-bending, and Emotional.

Mood is an explicit viewer preference rather than a guess about someone's feelings. It is saved locally per Jellyfin account and contributes a ranking boost when a candidate's genres or tags match the selected mood.

## Where recommendations appear
- Home orbit: movie-only recommendations, with the center suggestion rotating through the personalized movie pool.
- Featured For You: the same personalized ranking and mood signal.
- Android TV: the same mood selector, orbit suggestions, and Featured For You shelf.

## Privacy
Watch history and mood preferences are used by the app's local ranking logic. They are not sent to a third-party AI service. Jellyfin remains the source of library metadata and per-account watch history.
