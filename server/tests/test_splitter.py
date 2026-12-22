from zafiro_server.splitter import split_sentences


def test_empty_and_blank():
    assert split_sentences("") == []
    assert split_sentences("   \n  ") == []
    assert split_sentences("... !!") == []


def test_basic_split_keeps_punctuation():
    assert split_sentences("Hola. ¿Cómo estás? ¡Muy bien!") == ["Hola.", "¿Cómo estás?", "¡Muy bien!"]


def test_numbers_stay_intact():
    assert split_sentences("Mide 3,5 metros. Llega a las 10:30 y cuesta 2.50 pesos.") == [
        "Mide 3,5 metros.",
        "Llega a las 10:30 y cuesta 2.50 pesos.",
    ]


def test_abbreviations_do_not_split():
    assert split_sentences("El Sr. López llegó. La Dra. Pérez no.") == ["El Sr. López llegó.", "La Dra. Pérez no."]


def test_newlines_split():
    assert split_sentences("uno\ndos") == ["uno", "dos"]


def test_ellipsis_and_single_sentence():
    assert split_sentences("Bueno... no sé") == ["Bueno...", "no sé"]
    assert split_sentences("sin punto final") == ["sin punto final"]


def test_long_sentence_is_chunked_on_commas():
    text = ", ".join(["palabra"] * 120)
    parts = split_sentences(text)
    assert len(parts) > 1
    assert all(len(p) <= 300 for p in parts)
