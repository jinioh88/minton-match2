import { changeOfMeetup } from "@/server/meetup-api";

export const DELETE = changeOfMeetup("DELETE", "/participants/me");
