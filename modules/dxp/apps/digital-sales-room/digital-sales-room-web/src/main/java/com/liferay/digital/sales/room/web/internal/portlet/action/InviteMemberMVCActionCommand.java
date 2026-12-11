/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.digital.sales.room.web.internal.portlet.action;

import com.liferay.digital.sales.room.constants.DSRPortletKeys;
import com.liferay.digital.sales.room.constants.DSRTicketConstants;
import com.liferay.digital.sales.room.web.internal.display.context.InviteMemberDisplayContext;
import com.liferay.digital.sales.room.web.internal.util.InviteMemberUtil;
import com.liferay.portal.kernel.exception.NoSuchTicketException;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Ticket;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.portlet.bridges.mvc.BaseTransactionalMVCActionCommand;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.ServiceContextFactory;
import com.liferay.portal.kernel.service.TicketLocalService;
import com.liferay.portal.kernel.service.UserService;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.servlet.SessionMessages;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PrefsPropsUtil;
import com.liferay.portal.kernel.util.PropsKeys;
import com.liferay.portal.kernel.util.PropsValues;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import jakarta.portlet.ActionRequest;
import jakarta.portlet.ActionResponse;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author Stefano Motta
 */
@Component(
	property = {
		"jakarta.portlet.name=" + DSRPortletKeys.DSR_INVITE_MEMBER,
		"mvc.command.name=/digital_sales_room/invite_member"
	},
	service = MVCActionCommand.class
)
public class InviteMemberMVCActionCommand
	extends BaseTransactionalMVCActionCommand {

	@Override
	protected void doTransactionalCommand(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		Ticket ticket = _getTicket(actionRequest);

		if (ticket == null) {
			SessionErrors.add(actionRequest, NoSuchTicketException.class);

			actionResponse.setRenderParameter("mvcPath", "/error.jsp");

			return;
		}

		JSONObject jsonObject = _jsonFactory.createJSONObject(
			ticket.getExtraInfo());

		InviteMemberDisplayContext
			inviteDigitalSalesRoomRoomUserDisplayContext =
				new InviteMemberDisplayContext(
					jsonObject.getString("emailAddress"),
					_groupLocalService.getGroup(ticket.getClassPK()),
					_portal.getHttpServletRequest(actionRequest),
					ticket.getClassPK(),
					(ThemeDisplay)actionRequest.getAttribute(
						WebKeys.THEME_DISPLAY),
					ticket.getKey());

		actionRequest.setAttribute(
			WebKeys.PORTLET_DISPLAY_CONTEXT,
			inviteDigitalSalesRoomRoomUserDisplayContext);

		User user = _addUser(
			actionRequest, jsonObject.getString("emailAddress"));

		ticket = _ticketLocalService.fetchTicket(ticket.getTicketId());

		if (ticket != null) {
			InviteMemberUtil.addMember(ticket, user);
		}

		if (user.getStatus() == WorkflowConstants.STATUS_APPROVED) {
			SessionMessages.add(
				_portal.getHttpServletRequest(actionRequest), "userAdded",
				user.getEmailAddress());
		}
		else {
			SessionMessages.add(
				_portal.getHttpServletRequest(actionRequest), "userPending",
				user.getEmailAddress());
		}

		sendRedirect(actionRequest, actionResponse);
	}

	private User _addUser(ActionRequest actionRequest, String emailAddress)
		throws Exception {

		ThemeDisplay themeDisplay = (ThemeDisplay)actionRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		boolean autoPassword = true;
		String password1 = null;
		String password2 = null;

		if (PrefsPropsUtil.getBoolean(
				themeDisplay.getCompanyId(),
				PropsKeys.LOGIN_CREATE_ACCOUNT_ALLOW_CUSTOM_PASSWORD,
				PropsValues.LOGIN_CREATE_ACCOUNT_ALLOW_CUSTOM_PASSWORD)) {

			autoPassword = false;

			password1 = ParamUtil.getString(actionRequest, "password1");
			password2 = ParamUtil.getString(actionRequest, "password2");
		}

		return _userService.addUser(
			themeDisplay.getCompanyId(), autoPassword, password1, password2,
			false, ParamUtil.getString(actionRequest, "screenName"),
			emailAddress,
			LocaleUtil.fromLanguageId(
				ParamUtil.getString(actionRequest, "languageId")),
			ParamUtil.getString(actionRequest, "firstName"),
			ParamUtil.getString(actionRequest, "middleName"),
			ParamUtil.getString(actionRequest, "lastName"),
			ParamUtil.getLong(actionRequest, "prefixListTypeId"),
			ParamUtil.getLong(actionRequest, "suffixListTypeId"), true, 0, 1,
			1970, ParamUtil.getString(actionRequest, "jobTitle"), null, null,
			null, null, false,
			ServiceContextFactory.getInstance(
				User.class.getName(), actionRequest));
	}

	private Ticket _getTicket(ActionRequest actionRequest) {
		String ticketKey = ParamUtil.getString(actionRequest, "ticketKey");

		if (Validator.isNull(ticketKey)) {
			return null;
		}

		Ticket ticket = _ticketLocalService.fetchTicket(ticketKey);

		if ((ticket == null) ||
			(ticket.getType() != DSRTicketConstants.TYPE_INVITE_MEMBER)) {

			return null;
		}

		if (!ticket.isExpired()) {
			return ticket;
		}

		_ticketLocalService.deleteTicket(ticket);

		return null;
	}

	@Reference
	private GroupLocalService _groupLocalService;

	@Reference
	private JSONFactory _jsonFactory;

	@Reference
	private Portal _portal;

	@Reference
	private TicketLocalService _ticketLocalService;

	@Reference
	private UserService _userService;

}