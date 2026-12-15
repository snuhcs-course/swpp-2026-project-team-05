"""The 15 framing dimensions of the Media Frames Corpus (Card, Boydstun, Gross, Resnik, Smith, ACL 2015; codebook
Boydstun, Card, Gross, Resnik, Smith 2014), in Korean with a short gloss for the model."""
FRAMES = {
    "경제": "비용·이익·재정적 영향",
    "역량·자원": "인력·시설·예산 등 자원과 역량의 여부",
    "도덕": "옳고 그름, 윤리·종교적 가치",
    "공정·평등": "권리·혜택이 공정하게 분배되는지, 차별",
    "합법성·헌법·사법": "법·헌법·판결, 법적 권한과 절차",
    "정책 처방·평가": "정책이 효과적인지, 무엇을 해야 하는지",
    "범죄·처벌": "위법 행위, 처벌, 수사",
    "안보·방어": "국가 안보, 위협으로부터의 보호",
    "보건·안전": "건강, 안전, 사고 위험",
    "삶의 질": "개인과 공동체의 일상·복지에 미치는 영향",
    "문화적 정체성": "전통·관습·역사·정체성",
    "여론": "시민·여론의 반응, 여론조사, 시위",
    "정치": "정당·정치인의 전략, 정쟁, 선거·권력 다툼",
    "대외 평판·규제": "다른 나라·국제사회와의 관계, 대외 이미지",
    "기타": "위에 해당하지 않음",
}


def glossary() -> str:
    return "; ".join(f"{k}({v})" for k, v in FRAMES.items())
