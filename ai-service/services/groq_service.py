import os
from dotenv import load_dotenv
from groq import Groq
load_dotenv()
api_key = os.getenv("GROQ_API_KEY")
client = Groq(api_key=api_key)
MODEL_NAME = "openai/gpt-oss-120b"
MAX_COMPLETION_TOKENS = 16_384


def test_groq():
    response=client.chat.completions.create(
        model=MODEL_NAME,
        messages=[
            {
                "role": "user",
                "content": "Reply with exactly: BriefReady AI is connected!"
            }
        ]
    )
    return response.choices[0].message.content
